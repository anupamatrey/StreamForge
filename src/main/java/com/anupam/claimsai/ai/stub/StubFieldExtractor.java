package com.anupam.claimsai.ai.stub;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.anupam.claimsai.ai.FieldExtractor;
import com.anupam.claimsai.ai.FieldResult;
import com.anupam.claimsai.document.DocumentFields;
import com.anupam.claimsai.entity.DocType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Reads "Label: value" lines. A value containing '?' (an illegible character) gets low confidence,
 * which lets tests exercise the review path.
 */
@Component
@Profile("stub")
public class StubFieldExtractor implements FieldExtractor {

    private static final Map<String, List<String>> LABELS = Map.ofEntries(
            Map.entry("report_number", List.of("report number", "report no", "case number")),
            Map.entry("incident_date", List.of("date of incident", "incident date", "date of loss")),
            Map.entry("location", List.of("location", "place of incident")),
            Map.entry("officer_name", List.of("officer", "reporting officer")),
            Map.entry("estimate_number", List.of("estimate number", "estimate no")),
            Map.entry("estimate_date", List.of("estimate date", "date of estimate")),
            Map.entry("invoice_number", List.of("invoice number", "invoice no")),
            Map.entry("invoice_date", List.of("invoice date", "date of invoice")),
            Map.entry("total_amount", List.of("total amount", "total estimate", "total due", "total")),
            Map.entry("shop_name", List.of("shop", "repair shop", "body shop")),
            Map.entry("license_number", List.of("license number", "licence number", "dl number")),
            Map.entry("full_name", List.of("full name", "name")),
            Map.entry("expiry_date", List.of("expiry date", "expiration date", "expires")),
            Map.entry("date_of_birth", List.of("date of birth", "dob")),
            Map.entry("vin", List.of("vin", "vehicle identification number")),
            Map.entry("plate_number", List.of("plate number", "license plate", "plate")),
            Map.entry("owner_name", List.of("owner name", "registered owner", "owner")));

    @Override
    public List<FieldResult> extract(String text, DocType docType) {
        List<FieldResult> results = new ArrayList<>();
        if (text == null) {
            return results;
        }
        for (String field : DocumentFields.expected(docType)) {
            String value = find(text, LABELS.getOrDefault(field, List.of()));
            if (value != null) {
                results.add(new FieldResult(field, value, value.contains("?") ? 0.5 : 0.92, 1));
            }
        }
        return results;
    }

    private static String find(String text, List<String> labels) {
        for (String label : labels) {
            Matcher m = Pattern.compile("(?im)^[ \\t]*" + Pattern.quote(label) + "[ \\t]*[:\\-][ \\t]*(.+?)[ \\t]*$")
                    .matcher(text);
            if (m.find()) {
                return m.group(1);
            }
        }
        return null;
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
