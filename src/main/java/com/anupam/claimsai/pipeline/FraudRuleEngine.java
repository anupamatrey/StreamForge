package com.anupam.claimsai.pipeline;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.anupam.claimsai.ai.LocalComponent;
import com.anupam.claimsai.config.ClaimsReportProperties;
import com.anupam.claimsai.document.DocumentFields;
import com.anupam.claimsai.entity.Claim;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.ClaimVehicle;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.DocumentExtraction;
import com.anupam.claimsai.entity.ExtractedField;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FraudSignal;
import com.anupam.claimsai.entity.FraudSignalType;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.VehicleRole;
import com.anupam.claimsai.repository.ClaimFileRepository;
import com.anupam.claimsai.repository.ClaimVehicleRepository;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.DocumentExtractionRepository;
import com.anupam.claimsai.repository.ExtractedFieldRepository;
import com.anupam.claimsai.repository.FraudSignalRepository;
import com.anupam.claimsai.repository.ImageAnalysisRepository;
import com.anupam.claimsai.image.PerceptualHasher;
import org.springframework.stereotype.Component;

/**
 * Pure local (non-AI) fraud heuristics. Re-evaluated on every finalization: prior signals for the claim are
 * cleared and recomputed so the set always reflects the current data.
 */
@Component
public class FraudRuleEngine {

    private static final LocalComponent RULES = new LocalComponent("fraud-rules-v1");
    private static final Pattern LAT_LON = Pattern.compile("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*$");
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final ClaimFileRepository claimFiles;
    private final ImageAnalysisRepository imageAnalyses;
    private final DamageFindingRepository damageFindings;
    private final DocumentExtractionRepository documentExtractions;
    private final ExtractedFieldRepository extractedFields;
    private final ClaimVehicleRepository vehicles;
    private final FraudSignalRepository signals;
    private final AiCallRecorder recorder;
    private final ClaimsReportProperties props;

    public FraudRuleEngine(ClaimFileRepository claimFiles, ImageAnalysisRepository imageAnalyses,
                           DamageFindingRepository damageFindings, DocumentExtractionRepository documentExtractions,
                           ExtractedFieldRepository extractedFields, ClaimVehicleRepository vehicles,
                           FraudSignalRepository signals, AiCallRecorder recorder, ClaimsReportProperties props) {
        this.claimFiles = claimFiles;
        this.imageAnalyses = imageAnalyses;
        this.damageFindings = damageFindings;
        this.documentExtractions = documentExtractions;
        this.extractedFields = extractedFields;
        this.vehicles = vehicles;
        this.signals = signals;
        this.recorder = recorder;
        this.props = props;
    }

    /** Clears and recomputes fraud_signal rows for the claim; returns the newly created signals. */
    public List<FraudSignal> evaluate(Claim claim) {
        return recorder.record(claim.getId(), null, ProcessingStage.FRAUD_CHECK, RULES, () -> evaluateInternal(claim))
                .value();
    }

    private List<FraudSignal> evaluateInternal(Claim claim) {
        signals.deleteByClaimId(claim.getId());
        List<ClaimFile> files = claimFiles.findByClaimId(claim.getId());
        List<FraudSignal> found = new ArrayList<>();

        found.addAll(duplicateImages(claim, files));
        found.addAll(examMismatches(claim, files));
        found.addAll(preExistingDamage(claim));
        found.addAll(vinMismatch(claim));

        return found.isEmpty() ? List.of() : signals.saveAll(found);
    }

    private List<FraudSignal> duplicateImages(Claim claim, List<ClaimFile> files) {
        List<UUID> imageFileIds = files.stream().filter(f -> f.getFileKind() == FileKind.IMAGE).map(ClaimFile::getId)
                .toList();
        if (imageFileIds.size() < 2) {
            return List.of();
        }
        List<ImageAnalysis> analyses = imageAnalyses.findByFileIdIn(imageFileIds).stream()
                .filter(a -> a.getPerceptualHash() != null).toList();
        List<FraudSignal> out = new ArrayList<>();
        for (int i = 0; i < analyses.size(); i++) {
            for (int j = i + 1; j < analyses.size(); j++) {
                ImageAnalysis a = analyses.get(i);
                ImageAnalysis b = analyses.get(j);
                int distance = PerceptualHasher.hammingDistance(a.getPerceptualHash(), b.getPerceptualHash());
                if (distance <= props.duplicateHashDistance()) {
                    out.add(signal(claim.getId(), a.getFileId(), FraudSignalType.DUPLICATE_IMAGE,
                            confidenceFromDistance(distance),
                            Map.of("otherFileId", b.getFileId().toString(), "hammingDistance", distance)));
                }
            }
        }
        return out;
    }

    private List<FraudSignal> examMismatches(Claim claim, List<ClaimFile> files) {
        if (claim.getLossDate() == null) {
            return List.of();
        }
        List<UUID> imageFileIds = files.stream().filter(f -> f.getFileKind() == FileKind.IMAGE).map(ClaimFile::getId)
                .toList();
        if (imageFileIds.isEmpty()) {
            return List.of();
        }
        List<FraudSignal> out = new ArrayList<>();
        double[] lossLatLon = parseLatLon(claim.getLossLocation());
        for (ImageAnalysis a : imageAnalyses.findByFileIdIn(imageFileIds)) {
            if (a.getCaptureTime() != null) {
                long days = Math.abs(Duration.between(claim.getLossDate(), a.getCaptureTime()).toDays());
                if (days > props.examDateMismatchDays()) {
                    out.add(signal(claim.getId(), a.getFileId(), FraudSignalType.EXIF_DATE_MISMATCH, 0.6,
                            Map.of("captureTime", a.getCaptureTime().toString(), "lossDate", claim.getLossDate().toString(),
                                    "daysApart", days)));
                }
            }
            if (lossLatLon != null && a.getGpsLat() != null && a.getGpsLon() != null) {
                double km = haversineKm(lossLatLon[0], lossLatLon[1], a.getGpsLat().doubleValue(),
                        a.getGpsLon().doubleValue());
                if (km > props.locationMismatchKm()) {
                    out.add(signal(claim.getId(), a.getFileId(), FraudSignalType.EXIF_LOCATION_MISMATCH, 0.6,
                            Map.of("photoLat", a.getGpsLat(), "photoLon", a.getGpsLon(), "distanceKm",
                                    Math.round(km))));
                }
            }
        }
        return out;
    }

    private List<FraudSignal> preExistingDamage(Claim claim) {
        List<FraudSignal> out = new ArrayList<>();
        for (DamageFinding finding : damageFindings.findByClaimId(claim.getId())) {
            if (finding.isPreExistingSuspected()) {
                out.add(signal(claim.getId(), finding.getFileId(), FraudSignalType.PRE_EXISTING_DAMAGE, 0.5,
                        Map.of("findingId", finding.getId().toString(), "part", finding.getPart())));
            }
        }
        return out;
    }

    private List<FraudSignal> vinMismatch(Claim claim) {
        ClaimVehicle insured = vehicles.findByClaimId(claim.getId()).stream()
                .filter(v -> v.getRole() == VehicleRole.INSURED).findFirst().orElse(null);
        if (insured == null || insured.getVin() == null) {
            return List.of();
        }
        String insuredVin = insured.getVin().toUpperCase(Locale.ROOT);
        List<FraudSignal> out = new ArrayList<>();
        for (ExtractedField field : extractedFields.findByClaimId(claim.getId())) {
            if (!DocumentFields.VIN.equals(field.getFieldName())) {
                continue;
            }
            String value = field.getNormalizedValue() != null ? field.getNormalizedValue() : field.getRawValue();
            if (value == null) {
                continue;
            }
            String documentVin = value.strip().toUpperCase(Locale.ROOT);
            if (!documentVin.equals(insuredVin)) {
                UUID fileId = documentExtractions.findById(field.getDocumentId()).map(DocumentExtraction::getFileId)
                        .orElse(null);
                out.add(signal(claim.getId(), fileId, FraudSignalType.VIN_MISMATCH, 0.7,
                        Map.of("documentVin", documentVin, "vehicleVin", insuredVin)));
            }
        }
        return out;
    }

    private static FraudSignal signal(UUID claimId, UUID fileId, FraudSignalType type, double score,
                                      Map<String, ?> details) {
        FraudSignal s = new FraudSignal();
        s.setClaimId(claimId);
        s.setFileId(fileId);
        s.setSignalType(type);
        s.setScore(BigDecimal.valueOf(score).setScale(3, RoundingMode.HALF_UP));
        s.setDetails(new LinkedHashMap<>(details));
        return s;
    }

    private static double confidenceFromDistance(int distance) {
        return distance == 0 ? 0.95 : Math.max(0.5, 0.9 - distance * 0.05);
    }

    private static double[] parseLatLon(String lossLocation) {
        if (lossLocation == null) {
            return null;
        }
        Matcher m = LAT_LON.matcher(lossLocation);
        if (!m.matches()) {
            return null;
        }
        return new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }

    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }
}
