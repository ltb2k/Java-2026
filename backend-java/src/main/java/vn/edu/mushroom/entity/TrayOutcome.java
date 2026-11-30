package vn.edu.mushroom.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Embeddable
@Getter
@NoArgsConstructor
public class TrayOutcome {
    @Column(nullable = false)
    private String trayCode;
    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityKg;
    @Column(nullable = false)
    private String quality;
    @Column(nullable = false)
    private Integer recordedBy;
    @Column(nullable = false)
    private OffsetDateTime recordedAt;

    public TrayOutcome(String trayCode, BigDecimal quantityKg, String quality, Integer staffId) {
        this.trayCode = trayCode;
        this.quantityKg = quantityKg;
        this.quality = quality;
        this.recordedBy = staffId;
        this.recordedAt = OffsetDateTime.now();
    }
}
