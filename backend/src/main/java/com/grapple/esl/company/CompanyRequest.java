package com.grapple.esl.company;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CompanyRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 200) String tradeNameArabic,
        @Size(max = 50) @Pattern(regexp = "[0-9A-Za-z/-]*") String commercialRegistrationNumber,
        @Size(max = 50) @Pattern(regexp = "[0-9A-Za-z/-]*") String commercialPermitNumber,
        @Size(max = 50) @Pattern(regexp = "[0-9A-Za-z/-]*") String establishmentId,
        @Size(max = 100) String legalForm,
        @Size(max = 500) String businessActivity,
        LocalDate registrationDate,
        LocalDate registrationExpiryDate,
        @PositiveOrZero @Digits(integer = 15, fraction = 2) BigDecimal capitalQar,
        @Size(max = 500) String registeredAddress,
        @Email @Size(max = 254) String contactEmail,
        @Size(max = 40) @Pattern(regexp = "[+0-9() .-]*") String contactPhone) {}
