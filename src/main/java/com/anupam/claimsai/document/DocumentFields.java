package com.anupam.claimsai.document;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.anupam.claimsai.entity.DocType;

/** Field names per document type, and which of them are required. */
public final class DocumentFields {

    public static final String DATE_SUFFIX = "_date";
    public static final String AMOUNT_SUFFIX = "_amount";
    public static final String VIN = "vin";

    private static final Map<DocType, List<String>> REQUIRED = Map.of(
            DocType.POLICE_REPORT, List.of("report_number", "incident_date", "location"),
            DocType.REPAIR_ESTIMATE, List.of("estimate_number", "estimate_date", "total_amount"),
            DocType.INVOICE, List.of("invoice_number", "invoice_date", "total_amount"),
            DocType.DRIVER_LICENSE, List.of("license_number", "full_name", "expiry_date"),
            DocType.REGISTRATION, List.of("vin", "plate_number", "owner_name"));

    private static final Map<DocType, List<String>> OPTIONAL = Map.of(
            DocType.POLICE_REPORT, List.of("officer_name", "vin"),
            DocType.REPAIR_ESTIMATE, List.of("vin", "shop_name"),
            DocType.INVOICE, List.of("vin", "shop_name"),
            DocType.DRIVER_LICENSE, List.of("date_of_birth"),
            DocType.REGISTRATION, List.of("expiry_date"));

    private DocumentFields() {
    }

    public static List<String> required(DocType type) {
        return REQUIRED.getOrDefault(type, List.of());
    }

    public static List<String> expected(DocType type) {
        List<String> all = new java.util.ArrayList<>(required(type));
        all.addAll(OPTIONAL.getOrDefault(type, List.of()));
        return all;
    }

    public static Set<DocType> extractable() {
        return REQUIRED.keySet();
    }

    public static boolean isDate(String name) {
        return name.endsWith(DATE_SUFFIX) || name.equals("date_of_birth");
    }

    public static boolean isAmount(String name) {
        return name.endsWith(AMOUNT_SUFFIX);
    }
}
