package vn.edu.mushroom.entity.enums;

public enum GrowthStage {
    PREPARATION,
    INCUBATION,
    FRUITING,
    READY_TO_HARVEST,
    HARVESTED,
    COMPLETED;

    public String displayName() {
        return switch (this) {
            case PREPARATION -> "Chuẩn bị phôi";
            case INCUBATION -> "Ươm tơ";
            case FRUITING -> "Ra quả thể";
            case READY_TO_HARVEST -> "Sẵn sàng thu hoạch";
            case HARVESTED -> "Đã thu hoạch";
            case COMPLETED -> "Hoàn tất chu kỳ";
        };
    }
}
