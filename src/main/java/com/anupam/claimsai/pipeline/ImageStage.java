package com.anupam.claimsai.pipeline;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.anupam.claimsai.ai.AiException;
import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.ai.DamageAnalyzer;
import com.anupam.claimsai.ai.DamageFindingResult;
import com.anupam.claimsai.ai.LocalComponent;
import com.anupam.claimsai.ai.ShotTypeClassifier;
import com.anupam.claimsai.ai.ShotTypeResult;
import com.anupam.claimsai.ai.VehicleIdentifierReader;
import com.anupam.claimsai.ai.VehicleIdentifiers;
import com.anupam.claimsai.config.ImageProperties;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.entity.ShotType;
import com.anupam.claimsai.image.ExifData;
import com.anupam.claimsai.image.ExifExtractor;
import com.anupam.claimsai.image.ImageQualityChecker;
import com.anupam.claimsai.image.PerceptualHasher;
import com.anupam.claimsai.image.QualityResult;
import com.anupam.claimsai.pipeline.AiCallRecorder.Recorded;
import com.anupam.claimsai.service.ReviewTaskService;
import com.anupam.claimsai.service.VehicleService;
import com.anupam.claimsai.storage.FileStorageService;
import com.anupam.claimsai.util.VinValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Image pipeline: decode, quality check, EXIF, dHash, then AI shot type / damage / identifier reading.
 * Exact-duplicate (SHA-256) rejection already happened at upload time.
 */
@Component
public class ImageStage {

    private static final Logger log = LoggerFactory.getLogger(ImageStage.class);

    private static final LocalComponent QUALITY = new LocalComponent("image-quality-v1");
    private static final Set<ShotType> IDENTIFIER_SHOTS = EnumSet.of(ShotType.VIN, ShotType.ODOMETER, ShotType.PLATE);
    private static final Set<ShotType> NO_DAMAGE_SHOTS = EnumSet.of(ShotType.VIN, ShotType.ODOMETER,
            ShotType.PLATE, ShotType.INTERIOR);

    private final FileStorageService storage;
    private final ImageQualityChecker qualityChecker;
    private final ExifExtractor exifExtractor;
    private final PerceptualHasher hasher;
    private final ShotTypeClassifier shotClassifier;
    private final DamageAnalyzer damageAnalyzer;
    private final VehicleIdentifierReader identifierReader;
    private final AiCallRecorder recorder;
    private final ImageResultWriter writer;
    private final ReviewTaskService reviewTasks;
    private final VehicleService vehicles;
    private final ImageProperties props;

    public ImageStage(FileStorageService storage, ImageQualityChecker qualityChecker, ExifExtractor exifExtractor,
                      PerceptualHasher hasher, ShotTypeClassifier shotClassifier, DamageAnalyzer damageAnalyzer,
                      VehicleIdentifierReader identifierReader, AiCallRecorder recorder, ImageResultWriter writer,
                      ReviewTaskService reviewTasks, VehicleService vehicles, ImageProperties props) {
        this.storage = storage;
        this.qualityChecker = qualityChecker;
        this.exifExtractor = exifExtractor;
        this.hasher = hasher;
        this.shotClassifier = shotClassifier;
        this.damageAnalyzer = damageAnalyzer;
        this.identifierReader = identifierReader;
        this.recorder = recorder;
        this.writer = writer;
        this.reviewTasks = reviewTasks;
        this.vehicles = vehicles;
        this.props = props;
    }

    public StageResult process(ClaimFile file) throws IOException {
        UUID claimId = file.getClaimId();
        byte[] bytes;
        try (InputStream in = storage.open(file.getStorageKey())) {
            bytes = in.readAllBytes();
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) {
            return StageResult.rejected("Unreadable or unsupported image format. Please upload a JPEG or PNG.");
        }

        Recorded<QualityResult> quality = recorder.record(claimId, file.getId(), ProcessingStage.QUALITY_CHECK,
                QUALITY, () -> qualityChecker.check(image));
        QualityResult q = quality.value();
        ExifData exif = exifExtractor.extract(bytes);

        ImageAnalysis analysis = new ImageAnalysis();
        analysis.setFileId(file.getId());
        analysis.setRunId(quality.runId());
        analysis.setWidthPx(q.width());
        analysis.setHeightPx(q.height());
        analysis.setQualityScore(decimal(q.qualityScore()));
        analysis.setUsable(q.usable());
        analysis.setQualityIssues(q.issues());
        analysis.setCaptureTime(exif.captureTime());
        analysis.setGpsLat(exif.gpsLat() == null ? null : decimal(exif.gpsLat(), 6));
        analysis.setGpsLon(exif.gpsLon() == null ? null : decimal(exif.gpsLon(), 6));
        analysis.setExif(exif.exif());
        analysis.setPerceptualHash(hasher.dHash(image));

        if (!q.usable()) {
            writer.save(analysis, List.of());
            return StageResult.rejected("Image quality too low (" + String.join(", ", q.issues())
                    + "). Please re-upload a clearer photo.");
        }

        AiImage aiImage = new AiImage(file.getId(), bytes, file.getMimeType(), file.getOriginalFilename());
        try {
            return analyse(file, analysis, aiImage);
        } catch (RuntimeException e) {
            log.warn("AI analysis failed for file {}: {}", file.getId(), e.getClass().getSimpleName());
            writer.save(analysis, List.of());
            String reason = "AI analysis failed: " + e.getClass().getSimpleName();
            reviewTasks.create(claimId, file.getId(), ReviewTaskType.LOW_CONFIDENCE, reason);
            return StageResult.needsReview(reason);
        }
    }

    private StageResult analyse(ClaimFile file, ImageAnalysis analysis, AiImage aiImage) {
        UUID claimId = file.getClaimId();
        List<String> reviewReasons = new ArrayList<>();

        Recorded<ShotTypeResult> shot = recorder.record(claimId, file.getId(), ProcessingStage.IMAGE_ANALYSIS,
                shotClassifier, () -> shotClassifier.classify(aiImage));
        ShotType shotType = shot.value().shotType();
        if (shotType == null) {
            throw new AiException("Shot type missing from model output");
        }
        analysis.setShotType(shotType);
        analysis.setRunId(shot.runId());
        if (shot.value().confidence() < props.lowConfidenceThreshold()) {
            reviewReasons.add("Low confidence shot type " + shotType);
        }

        UUID vehicleId = vehicles.insuredVehicleId(claimId);
        if (IDENTIFIER_SHOTS.contains(shotType)) {
            vehicleId = readIdentifiers(file, aiImage, shotType, reviewReasons, vehicleId);
        }

        List<DamageFinding> findings = new ArrayList<>();
        if (!NO_DAMAGE_SHOTS.contains(shotType)) {
            Recorded<List<DamageFindingResult>> damage = recorder.record(claimId, file.getId(),
                    ProcessingStage.IMAGE_ANALYSIS, damageAnalyzer, () -> damageAnalyzer.analyze(aiImage, shotType));
            for (DamageFindingResult r : damage.value()) {
                findings.add(toEntity(file, damage.runId(), vehicleId, r));
                if (r.confidence() < props.lowConfidenceThreshold()) {
                    reviewReasons.add("Low confidence damage finding on " + r.part());
                }
            }
        }

        writer.save(analysis, findings);
        if (reviewReasons.isEmpty()) {
            return StageResult.processed();
        }
        String reason = String.join("; ", reviewReasons);
        boolean validationFailure = reviewReasons.stream().anyMatch(r -> r.startsWith("Invalid VIN"));
        reviewTasks.create(claimId, file.getId(),
                validationFailure ? ReviewTaskType.VALIDATION_FAILED : ReviewTaskType.LOW_CONFIDENCE, reason);
        return StageResult.needsReview(reason);
    }

    private UUID readIdentifiers(ClaimFile file, AiImage aiImage, ShotType shotType, List<String> reviewReasons,
                                 UUID currentVehicleId) {
        Recorded<VehicleIdentifiers> read = recorder.record(file.getClaimId(), file.getId(),
                ProcessingStage.IMAGE_ANALYSIS, identifierReader, () -> identifierReader.read(aiImage, shotType));
        VehicleIdentifiers ids = read.value();
        if (ids == null || ids.isEmpty()) {
            reviewReasons.add("No " + shotType + " value could be read");
            return currentVehicleId;
        }
        if (ids.confidence() < props.lowConfidenceThreshold()) {
            reviewReasons.add("Low confidence " + shotType + " reading");
        }
        VehicleIdentifiers accepted = ids;
        if (ids.vin() != null && !VinValidator.isValid(ids.vin())) {
            reviewReasons.add("Invalid VIN check digit");
            accepted = new VehicleIdentifiers(null, ids.plateNumber(), ids.odometerKm(), ids.confidence());
        }
        return accepted.isEmpty() ? currentVehicleId : vehicles.applyIdentifiers(file.getClaimId(), accepted);
    }

    private DamageFinding toEntity(ClaimFile file, UUID runId, UUID vehicleId, DamageFindingResult r) {
        if (r.part() == null || r.part().isBlank() || r.damageType() == null || r.severity() == null) {
            throw new AiException("Incomplete damage finding in model output");
        }
        DamageFinding f = new DamageFinding();
        f.setClaimId(file.getClaimId());
        f.setFileId(file.getId());
        f.setVehicleId(vehicleId);
        f.setRunId(runId);
        f.setPart(r.part());
        f.setZone(r.zone());
        f.setDamageType(r.damageType());
        f.setSeverity(r.severity());
        f.setConfidence(decimal(Math.max(0.0, Math.min(1.0, r.confidence()))));
        f.setBbox(r.bbox());
        f.setDescription(r.description());
        f.setPreExistingSuspected(r.preExistingSuspected());
        return f;
    }

    private static BigDecimal decimal(double value) {
        return decimal(value, 3);
    }

    private static BigDecimal decimal(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP);
    }
}
