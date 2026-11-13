package com.anupam.claimsai.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.anupam.claimsai.ai.VehicleIdentifiers;
import com.anupam.claimsai.ai.stub.StubDamageAnalyzer;
import com.anupam.claimsai.ai.stub.StubShotTypeClassifier;
import com.anupam.claimsai.ai.stub.StubVehicleIdentifierReader;
import com.anupam.claimsai.config.ImageProperties;
import com.anupam.claimsai.entity.ClaimFile;
import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.FileKind;
import com.anupam.claimsai.entity.FileStatus;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.entity.ShotType;
import com.anupam.claimsai.image.ExifExtractor;
import com.anupam.claimsai.image.ImageQualityChecker;
import com.anupam.claimsai.image.ImageQualityCheckerTest;
import com.anupam.claimsai.image.PerceptualHasher;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import com.anupam.claimsai.service.ReviewTaskService;
import com.anupam.claimsai.service.VehicleService;
import com.anupam.claimsai.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Runs the real stage code with the stub AI implementations; only persistence is mocked. */
class ImageStageTest {

    private final FileStorageService storage = mock(FileStorageService.class);
    private final ProcessingRunRepository runs = mock(ProcessingRunRepository.class);
    private final ImageResultWriter writer = mock(ImageResultWriter.class);
    private final ReviewTaskService reviewTasks = mock(ReviewTaskService.class);
    private final VehicleService vehicles = mock(VehicleService.class);
    private ImageStage stage;

    @BeforeEach
    void setUp() {
        when(runs.save(any(ProcessingRun.class))).thenAnswer(inv -> {
            ProcessingRun run = inv.getArgument(0);
            if (run.getId() == null) {
                run.setId(UUID.randomUUID());
            }
            return run;
        });
        ImageProperties props = new ImageProperties(0, 0, 0, 0, 0, 0);
        stage = new ImageStage(storage, new ImageQualityChecker(props), new ExifExtractor(), new PerceptualHasher(),
                new StubShotTypeClassifier(), new StubDamageAnalyzer(), new StubVehicleIdentifierReader(),
                new AiCallRecorder(runs), writer, reviewTasks, vehicles, props);
    }

    private ClaimFile fileWith(String filename, BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return fileWith(filename, out.toByteArray());
    }

    private ClaimFile fileWith(String filename, byte[] bytes) {
        ClaimFile file = new ClaimFile();
        file.setId(UUID.randomUUID());
        file.setClaimId(UUID.randomUUID());
        file.setFileKind(FileKind.IMAGE);
        file.setOriginalFilename(filename);
        file.setMimeType("image/png");
        file.setStorageKey("k-" + filename);
        when(storage.open("k-" + filename)).thenReturn(new ByteArrayInputStream(bytes));
        return file;
    }

    @Test
    void goodDamagePhotoIsProcessedWithFindings() throws IOException {
        ClaimFile file = fileWith("front.png", ImageQualityCheckerTest.noise(800, 600, 7));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.PROCESSED, result.status());
        ArgumentCaptor<ImageAnalysis> analysis = ArgumentCaptor.forClass(ImageAnalysis.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DamageFinding>> findings = ArgumentCaptor.forClass(List.class);
        verify(writer).save(analysis.capture(), findings.capture());
        assertTrue(analysis.getValue().getUsable());
        assertTrue(analysis.getValue().getShotType() != null);
        assertEquals(16, analysis.getValue().getPerceptualHash().length());
        assertFalse(findings.getValue().isEmpty());
        verify(runs, org.mockito.Mockito.atLeast(3)).save(any(ProcessingRun.class));
    }

    @Test
    void poorQualityImageIsRejectedWithReasonAndNoAiCalls() throws IOException {
        ClaimFile file = fileWith("blur.png", ImageQualityCheckerTest.solid(800, 600, java.awt.Color.GRAY));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.REJECTED, result.status());
        assertTrue(result.reason().contains("blurry"));
        verify(writer).save(any(ImageAnalysis.class), eq(List.of()));
    }

    @Test
    void undecodableBytesAreRejected() throws IOException {
        StageResult result = stage.process(fileWith("junk.png", new byte[]{1, 2, 3}));

        assertEquals(FileStatus.REJECTED, result.status());
        verify(writer, never()).save(any(), any());
    }

    @Test
    void vinPhotoWithValidVinUpdatesVehicle() throws IOException {
        ClaimFile file = fileWith("vin.png", ImageQualityCheckerTest.noise(800, 600, 8));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.PROCESSED, result.status());
        ArgumentCaptor<VehicleIdentifiers> ids = ArgumentCaptor.forClass(VehicleIdentifiers.class);
        verify(vehicles).applyIdentifiers(eq(file.getClaimId()), ids.capture());
        assertEquals(StubVehicleIdentifierReader.VALID_VIN, ids.getValue().vin());
    }

    @Test
    void invalidVinCheckDigitCreatesValidationReviewTask() throws IOException {
        ClaimFile file = fileWith("badvin.png", ImageQualityCheckerTest.noise(800, 600, 9));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        verify(reviewTasks).create(eq(file.getClaimId()), eq(file.getId()), eq(ReviewTaskType.VALIDATION_FAILED),
                any());
        verify(vehicles, never()).applyIdentifiers(any(), any());
    }

    @Test
    void lowConfidenceFindingCreatesReviewTask() throws IOException {
        ClaimFile file = fileWith("lowconf.png", ImageQualityCheckerTest.noise(800, 600, 10));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.NEEDS_REVIEW, result.status());
        verify(reviewTasks).create(eq(file.getClaimId()), eq(file.getId()), eq(ReviewTaskType.LOW_CONFIDENCE),
                any());
    }

    @Test
    void odometerPhotoSkipsDamageAnalysis() throws IOException {
        ClaimFile file = fileWith("odometer.png", ImageQualityCheckerTest.noise(800, 600, 11));

        StageResult result = stage.process(file);

        assertEquals(FileStatus.PROCESSED, result.status());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DamageFinding>> findings = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<ImageAnalysis> analysis = ArgumentCaptor.forClass(ImageAnalysis.class);
        verify(writer).save(analysis.capture(), findings.capture());
        assertEquals(ShotType.ODOMETER, analysis.getValue().getShotType());
        assertTrue(findings.getValue().isEmpty());
    }
}
