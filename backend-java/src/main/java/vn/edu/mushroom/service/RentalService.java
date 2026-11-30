package vn.edu.mushroom.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.mushroom.dto.request.AssignTraysRequest;
import vn.edu.mushroom.dto.request.CancelRentalRequest;
import vn.edu.mushroom.dto.request.RejectRentalRequest;
import vn.edu.mushroom.dto.request.RentalRequest;
import vn.edu.mushroom.dto.request.TrayOutcomeRequest;
import vn.edu.mushroom.entity.enums.GrowthStage;
import java.math.BigDecimal;
import vn.edu.mushroom.dto.response.RentalResponse;
import vn.edu.mushroom.entity.*;
import vn.edu.mushroom.entity.enums.PackageStatus;
import vn.edu.mushroom.entity.enums.RentalStatus;
import vn.edu.mushroom.entity.enums.TrayStatus;
import vn.edu.mushroom.entity.enums.UserStatus;
import vn.edu.mushroom.exception.AppException;
import vn.edu.mushroom.repository.*;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class RentalService {

    private final RentalRepository rentalRepository;
    private final UserRepository userRepository;
    private final RentalPackageRepository packageRepository;
    private final TrayRepository trayRepository;
    private final GrowthLogRepository growthLogRepository;
    private final LinkCodeRepository linkCodeRepository;

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private String generateLinkCode() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    @Transactional
    public RentalResponse requestRental(Integer customerId, RentalRequest request) {
        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> AppException.notFound("Khách hàng không tồn tại"));

        if (!customer.getIsActive() || customer.getStatus() == UserStatus.DISABLED) {
            throw AppException.forbidden("Tài khoản không đủ điều kiện thuê khay");
        }

        RentalPackage pkg = packageRepository.findById(request.getPackage_id())
                .orElseThrow(() -> AppException.notFound("Gói thuê đã chọn không tồn tại"));

        if (pkg.getStatus() != PackageStatus.ACTIVE) {
            throw AppException.badRequest("Gói thuê đã chọn không tồn tại hoặc đã ngưng hoạt động");
        }

        int qty = request.getQuantity() != null ? request.getQuantity() : 1;
        if (qty < 1 || qty > 5) {
            throw AppException.badRequest("Số lượng khay thuê phải từ 1 đến 5 khay");
        }

        Rental rental = Rental.builder()
                .customer(customer)
                .rentalPackage(pkg)
                .quantity(qty)
                .status(RentalStatus.PENDING)
                .notes(request.getNotes() != null ? request.getNotes().trim() : null)
                .build();

        return RentalResponse.fromEntity(rentalRepository.save(rental));
    }

    @Transactional(readOnly = true)
    public List<RentalResponse> listRentals(Integer customerId, RentalStatus status, String role) {
        Integer filterCustomerId = "CUSTOMER".equals(role) ? customerId : null;
        List<Rental> rentals = rentalRepository.findRentalsWithFilters(filterCustomerId, status);

        return rentals.stream().map(r -> {
            RentalResponse resp = RentalResponse.fromEntity(r);
            linkCodeRepository.findActiveByRentalId(r.getId()).ifPresent(lc -> {
                resp.setActive_link_code(lc.getCode());
                resp.setLink_code_expires_at(lc.getExpiresAt());
            });
            return resp;
        }).toList();
    }

    @Transactional(readOnly = true)
    public RentalResponse getRentalById(Integer id, Integer customerId, String role) {
        Rental rental = rentalRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("Yêu cầu thuê không tồn tại"));

        if ("CUSTOMER".equals(role) && !rental.getCustomer().getId().equals(customerId)) {
            throw AppException.forbidden("Bạn không có quyền truy cập yêu cầu thuê này");
        }

        RentalResponse resp = RentalResponse.fromEntity(rental);
        linkCodeRepository.findActiveByRentalId(rental.getId()).ifPresent(lc -> {
            resp.setActive_link_code(lc.getCode());
            resp.setLink_code_expires_at(lc.getExpiresAt());
            resp.setLink_code_used_at(lc.getUsedAt());
        });
        return resp;
    }

    @Transactional
    public RentalResponse approveRental(Integer rentalId, Integer staffId) {
        Rental rental = rentalRepository.findForUpdate(rentalId)
                .orElseThrow(() -> AppException.notFound("Yêu cầu thuê không tồn tại"));

        if (rental.getStatus() != RentalStatus.PENDING) {
            throw AppException.badRequest("Chỉ có thể duyệt yêu cầu ở trạng thái PENDING. Trạng thái hiện tại: " + rental.getStatus());
        }

        User staff = staffId != null ? userRepository.findById(staffId).orElse(null) : null;
        rental.setStatus(RentalStatus.APPROVED);
        rental.setApprovedBy(staff);
        rental.setApprovedAt(OffsetDateTime.now());

        return RentalResponse.fromEntity(rentalRepository.save(rental));
    }

    @Transactional
    public RentalResponse rejectRental(Integer rentalId, Integer staffId, RejectRentalRequest request) {
        Rental rental = rentalRepository.findForUpdate(rentalId)
                .orElseThrow(() -> AppException.notFound("Yêu cầu thuê không tồn tại"));

        if (rental.getStatus() != RentalStatus.PENDING) {
            throw AppException.badRequest("Chỉ có thể từ chối yêu cầu ở trạng thái PENDING. Trạng thái hiện tại: " + rental.getStatus());
        }

        User staff = staffId != null ? userRepository.findById(staffId).orElse(null) : null;
        rental.setStatus(RentalStatus.REJECTED);
        rental.setApprovedBy(staff);
        rental.setApprovedAt(OffsetDateTime.now());
        rental.setRejectionReason(request != null && request.getReason() != null ? request.getReason().trim() : "Yêu cầu bị từ chối");

        return RentalResponse.fromEntity(rentalRepository.save(rental));
    }

    @Transactional
    public Map<String, Object> assignTrays(Integer rentalId, Integer staffId, AssignTraysRequest request) {
        Rental rental = rentalRepository.findForUpdate(rentalId)
                .orElseThrow(() -> AppException.notFound("Yêu cầu thuê không tồn tại"));

        if (rental.getStatus() != RentalStatus.APPROVED && rental.getStatus() != RentalStatus.PENDING) {
            throw AppException.badRequest("Không thể gán khay cho yêu cầu ở trạng thái " + rental.getStatus());
        }

        List<Integer> trayIds = request.getTray_ids();
        if (trayIds == null || trayIds.size() != rental.getQuantity()) {
            throw AppException.badRequest("Vui lòng gán đúng " + rental.getQuantity() + " khay cho hợp đồng này");
        }
        Set<Integer> distinctTrayIds = new HashSet<>(trayIds);
        if (distinctTrayIds.size() != trayIds.size() || distinctTrayIds.contains(null)) {
            throw AppException.badRequest("Danh sách khay phải gồm các ID hợp lệ và không trùng nhau");
        }
        List<Tray> trays = trayRepository.lockForAssignment(trayIds);

        if (trays.size() != trayIds.size()) {
            throw AppException.badRequest("Một hoặc nhiều khay không tồn tại");
        }

        for (Tray tray : trays) {
            if (tray.getCleaningRentalId() != null || tray.getIsArchived() || tray.getStatus() != TrayStatus.AVAILABLE) {
                throw AppException.badRequest("Khay " + tray.getCode() + " không ở trạng thái sẵn sàng (AVAILABLE) để gán");
            }
        }

        // Update trays to ASSIGNED
        trays.forEach(t -> t.setStatus(TrayStatus.ASSIGNED));
        trayRepository.saveAll(trays);

        User staff = staffId != null ? userRepository.findById(staffId).orElse(null) : null;
        rental.setStatus(RentalStatus.ASSIGNED);
        if (rental.getApprovedBy() == null) {
            rental.setApprovedBy(staff);
            rental.setApprovedAt(OffsetDateTime.now());
        }
        rental.setPrimaryTray(trays.get(0));
        rental.setAssignedTrays(new HashSet<>(trays));
        Rental savedRental = rentalRepository.save(rental);

        // Generate link code valid for 24h
        String code = generateLinkCode();
        OffsetDateTime expiresAt = OffsetDateTime.now().plusHours(24);

        LinkCode linkCode = LinkCode.builder()
                .rental(savedRental)
                .code(code)
                .expiresAt(expiresAt)
                .build();
        linkCodeRepository.save(linkCode);

        Map<String, Object> result = new HashMap<>();
        result.put("rental", RentalResponse.fromEntity(savedRental));
        result.put("link_code", code);
        result.put("expires_at", expiresAt);
        return result;
    }

    @Transactional
    public RentalResponse linkWithCode(Integer customerId, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw AppException.badRequest("Vui lòng nhập mã liên kết hợp lệ");
        }

        String code = rawCode.toUpperCase().trim();
        LinkCode linkCode = linkCodeRepository.findByCode(code)
                .orElseThrow(() -> AppException.notFound("Mã liên kết không tồn tại"));

        if (linkCode.isUsed()) {
            throw AppException.badRequest("Mã liên kết này đã được sử dụng trước đó");
        }

        if (linkCode.isExpired()) {
            throw AppException.badRequest("Mã liên kết đã hết hạn (chỉ có hiệu lực trong vòng 24 giờ kể từ khi cấp)");
        }

        Rental rental = linkCode.getRental();
        if (!rental.getCustomer().getId().equals(customerId)) {
            throw AppException.forbidden("Mã liên kết này không thuộc về tài khoản của bạn");
        }

        if (rental.getStatus() != RentalStatus.ASSIGNED) {
            throw AppException.badRequest("Hợp đồng thuê không ở trạng thái chờ liên kết (ASSIGNED). Trạng thái hiện tại: " + rental.getStatus());
        }

        // Mark code used
        linkCode.setUsedAt(OffsetDateTime.now());
        linkCodeRepository.save(linkCode);

        // Calculate lease period
        int durationDays = rental.getRentalPackage() != null ? rental.getRentalPackage().getDurationDays() : 30;
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusDays(durationDays);

        rental.setStatus(RentalStatus.ACTIVE);
        rental.setStartDate(startDate);
        rental.setEndDate(endDate);
        Rental activeRental = rentalRepository.save(rental);

        // Update assigned trays to RENTED
        if (activeRental.getAssignedTrays() != null) {
            activeRental.getAssignedTrays().forEach(t -> {
                t.setStatus(TrayStatus.RENTED);
                growthLogRepository.save(GrowthLog.builder().tray(t).rentalId(activeRental.getId())
                        .stage(t.getGrowthStage()).notes("Bắt đầu kỳ thuê").build());
            });
            trayRepository.saveAll(activeRental.getAssignedTrays());
        }

        return RentalResponse.fromEntity(activeRental);
    }

    @Transactional
    public void finalizeTray(Integer rentalId, Integer trayId, Integer staffId, TrayOutcomeRequest request) {
        Rental rental = lockedRental(rentalId);
        if (rental.getStatus() != RentalStatus.ACTIVE)
            throw AppException.badRequest("Chỉ chốt kết quả cho hợp đồng đang hoạt động");
        trayRepository.lockForAssignment(List.of(trayId));
        Set<Tray> trays = rental.cycleTrays();
        if (trays.size() != rental.getQuantity())
            throw AppException.conflict("Số khay đã gán chưa khớp với hợp đồng");
        Tray tray = memberTray(trays, trayId);
        if (rental.getOutcomes().containsKey(trayId))
            throw AppException.conflict("Khay này đã chốt kết quả");
        rental.getOutcomes().put(trayId, new TrayOutcome(tray.getCode(), request.quantityKg(), request.quality().trim(), staffId));
        if (tray.getGrowthStage() != GrowthStage.COMPLETED) {
            tray.setGrowthStage(GrowthStage.COMPLETED);
            growthLogRepository.save(GrowthLog.builder().tray(tray).rentalId(rentalId)
                    .stage(GrowthStage.COMPLETED).notes("Chốt kết quả cuối kỳ")
                    .createdBy(userRepository.getReferenceById(staffId)).build());
        }
        if (rental.getOutcomes().size() == trays.size()) {
            rental.setCompletionReport(buildReport(rental));
            rental.setStatus(RentalStatus.COMPLETED);
            trays.forEach(t -> awaitCleaning(rental, t));
        }
    }

    private String buildReport(Rental rental) {
        StringBuilder report = new StringBuilder("BÁO CÁO KẾT QUẢ HỢP ĐỒNG #").append(rental.getId())
                .append("\nKhách hàng: ").append(rental.getCustomer().getFullName())
                .append("\nGói thuê: ").append(rental.getRentalPackage() == null ? "—" : rental.getRentalPackage().getName())
                .append("\nNgày chốt: ").append(LocalDate.now()).append("\n");
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : new TreeMap<>(rental.getOutcomes()).entrySet()) {
            TrayOutcome outcome = entry.getValue();
            report.append("\n").append(outcome.getTrayCode()).append(": ")
                    .append(outcome.getQuantityKg().stripTrailingZeros().toPlainString()).append(" kg — ")
                    .append(outcome.getQuality()).append("\n");
            report.append("Nhật ký sinh trưởng:\n");
            for (GrowthLog log : growthLogRepository.findForReport(rental.getId(), entry.getKey())) {
                report.append("  ").append(log.getCreatedAt().format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                        .append(" | ").append(log.getStage().displayName())
                        .append(" | ").append(log.getCreatedBy() == null ? "Hệ thống" : log.getCreatedBy().getFullName());
                if (log.getNotes() != null && !log.getNotes().isBlank()) report.append(" | ").append(log.getNotes());
                report.append('\n');
            }
            total = total.add(outcome.getQuantityKg());
        }
        return report.append("\nTổng sản lượng: ").append(total.stripTrailingZeros().toPlainString()).append(" kg\n").toString();
    }

    @Transactional(readOnly = true)
    public String report(Integer rentalId, Integer customerId) {
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> AppException.notFound("Không tìm thấy hợp đồng"));
        if (!rental.getCustomer().getId().equals(customerId))
            throw AppException.forbidden("Báo cáo không thuộc tài khoản này");
        if (rental.getStatus() != RentalStatus.COMPLETED || rental.getCompletionReport() == null)
            throw AppException.badRequest("Hợp đồng chưa có báo cáo đã chốt");
        return rental.getCompletionReport();
    }

    private Rental lockedRental(Integer id) {
        return rentalRepository.findForUpdate(id).orElseThrow(() -> AppException.notFound("Không tìm thấy hợp đồng"));
    }

    private Tray memberTray(Set<Tray> trays, Integer id) {
        return trays.stream().filter(t -> id.equals(t.getId())).findFirst()
                .orElseThrow(() -> AppException.badRequest("Khay không thuộc hợp đồng"));
    }

    private void awaitCleaning(Rental rental, Tray tray) {
        tray.setCleaningRentalId(rental.getId());
        tray.setStatus(TrayStatus.MAINTENANCE);
    }

    @Transactional
    public void confirmCleaning(Integer rentalId, Integer trayId) {
        Rental rental = lockedRental(rentalId);
        Tray tray = memberTray(rental.cycleTrays(), trayId);
        if (!rentalId.equals(tray.getCleaningRentalId()))
            throw AppException.conflict("Khay không chờ xác nhận vệ sinh cho hợp đồng này");
        tray.setCleaningRentalId(null);
        tray.setGrowthStage(GrowthStage.PREPARATION);
        tray.setGrowthDay(1);
        tray.setStatus(tray.getIsArchived() ? TrayStatus.MAINTENANCE : TrayStatus.AVAILABLE);
    }

    @Transactional
    public RentalResponse cancelRental(Integer rentalId, Integer userId, String role, CancelRentalRequest request) {
        Rental rental = rentalRepository.findForUpdate(rentalId)
                .orElseThrow(() -> AppException.notFound("Yêu cầu thuê không tồn tại"));

        if ("CUSTOMER".equals(role)) {
            if (!rental.getCustomer().getId().equals(userId)) {
                throw AppException.forbidden("Bạn không có quyền hủy yêu cầu này");
            }
            if (rental.getStatus() != RentalStatus.PENDING) {
                throw AppException.badRequest("Khách hàng chỉ có thể hủy yêu cầu khi đang ở trạng thái PENDING");
            }
        }

        if (rental.getStatus() == RentalStatus.COMPLETED || rental.getStatus() == RentalStatus.CANCELLED ||
                rental.getStatus() == RentalStatus.REJECTED || !rental.getOutcomes().isEmpty())
            throw AppException.badRequest("Không thể hủy hợp đồng đã đóng hoặc đã chốt kết quả khay");
        if (rental.getStatus() == RentalStatus.ACTIVE) {
            rental.cycleTrays().forEach(t -> awaitCleaning(rental, t));
        } else if (rental.getAssignedTrays() != null) {
            rental.getAssignedTrays().forEach(t -> t.setStatus(TrayStatus.AVAILABLE));
            trayRepository.saveAll(rental.getAssignedTrays());
        }

        rental.setStatus(RentalStatus.CANCELLED);
        rental.setRejectionReason(request != null && request.getReason() != null ? request.getReason().trim() : "Đã hủy theo yêu cầu");

        return RentalResponse.fromEntity(rentalRepository.save(rental));
    }
}
