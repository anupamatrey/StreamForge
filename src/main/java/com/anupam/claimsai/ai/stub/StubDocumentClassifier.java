package com.anupam.claimsai.ai.stub;

import java.util.Locale;

import com.anupam.claimsai.ai.DocumentClassification;
import com.anupam.claimsai.ai.DocumentClassifier;
import com.anupam.claimsai.entity.DocType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Keyword-based classifier so the document pipeline runs without any API key. */
@Component
@Profile("stub")
public class StubDocumentClassifier implements DocumentClassifier {

    @Override
    public DocumentClassification classify(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (t.contains("police report") || t.contains("incident report")) {
            return new DocumentClassification(DocType.POLICE_REPORT, 0.93);
        }
        if (t.contains("repair estimate") || t.contains("estimate of repair")) {
            return new DocumentClassification(DocType.REPAIR_ESTIMATE, 0.92);
        }
        if (t.contains("invoice")) {
            return new DocumentClassification(DocType.INVOICE, 0.9);
        }
        if (t.contains("driver license") || t.contains("driver's license") || t.contains("driving licence")) {
            return new DocumentClassification(DocType.DRIVER_LICENSE, 0.92);
        }
        if (t.contains("vehicle registration")) {
            return new DocumentClassification(DocType.REGISTRATION, 0.9);
        }
        return new DocumentClassification(DocType.UNKNOWN, 0.3);
    }

    @Override
    public String provider() {
        return StubSupport.PROVIDER;
    }

    @Override
    public String modelName() {
        return StubSupport.MODEL;
    }

    @Override
    public String promptVersion() {
        return "stub-v1";
    }
}
