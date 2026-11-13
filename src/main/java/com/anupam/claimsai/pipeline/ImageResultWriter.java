package com.anupam.claimsai.pipeline;

import java.util.List;

import com.anupam.claimsai.entity.DamageFinding;
import com.anupam.claimsai.entity.ImageAnalysis;
import com.anupam.claimsai.repository.DamageFindingRepository;
import com.anupam.claimsai.repository.ImageAnalysisRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ImageResultWriter {

    private final ImageAnalysisRepository analyses;
    private final DamageFindingRepository findings;

    public ImageResultWriter(ImageAnalysisRepository analyses, DamageFindingRepository findings) {
        this.analyses = analyses;
        this.findings = findings;
    }

    /** Replaces any previous result for the file so reprocessing never duplicates findings. */
    @Transactional
    public void save(ImageAnalysis analysis, List<DamageFinding> newFindings) {
        findings.deleteAll(findings.findByFileId(analysis.getFileId()));
        findings.flush();
        analyses.save(analysis);
        findings.saveAll(newFindings);
    }
}
