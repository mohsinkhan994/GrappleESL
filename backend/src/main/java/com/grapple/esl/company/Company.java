package com.grapple.esl.company;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Company(
        String id,
        String name,
        String created,
        String tradeNameArabic,
        String commercialRegistrationNumber,
        String commercialPermitNumber,
        String establishmentId,
        String legalForm,
        String businessActivity,
        LocalDate registrationDate,
        LocalDate registrationExpiryDate,
        BigDecimal capitalQar,
        String registeredAddress,
        String contactEmail,
        String contactPhone,
        Boolean active,
        String updated,
        String registrationStatus) {
    public Company {
        if (active == null) active = true;
        if (updated == null) updated = created;
        if (registrationStatus == null) registrationStatus = "approved";
    }

    public Company(String id, String name, String created) {
        this(
                id,
                name,
                created,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                true,
                created,
                "approved");
    }
}
