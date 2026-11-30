package vn.edu.mushroom.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record TrayOutcomeRequest(
        @NotNull @PositiveOrZero @Digits(integer = 9, fraction = 3) BigDecimal quantityKg,
        @NotBlank @Size(max = 200) String quality
) {}
