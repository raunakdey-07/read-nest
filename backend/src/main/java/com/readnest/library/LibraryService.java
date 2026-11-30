package com.readnest.library;

import com.readnest.common.ApiException;
import com.readnest.common.GeoUtils;
import com.readnest.files.FileStorageService;
import com.readnest.kyc.KycService;
import com.readnest.kyc.KycStatus;
import com.readnest.kyc.OwnerKyc;
import com.readnest.kyc.OwnerKycRepository;
import com.readnest.library.LibraryDtos.*;
import com.readnest.notification.NotificationService;
import com.readnest.review.ReviewDtos.RatingStats;
import com.readnest.review.ReviewService;
import com.readnest.settings.PlatformSettings;
import java.time.LocalDate;
import com.readnest.staff.StaffRepository;
import com.readnest.staff.StaffUser;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.stream.Collectors;

/** All business rules about libraries, seats and library photos. Controllers stay thin and call this. */
@Service
public class LibraryService {

    private static final int MAX_PHOTOS = 12;
    private static final int MAX_TOURS = 3;

    private final LibraryRepository libraries;
    private final SeatRepository seats;
    private final StaffRepository staff;
    private final LibraryMediaRepository media;
    private final OwnerKycRepository kycRepo;
    private final KycService kyc;
    private final FileStorageService files;
    private final ReviewService reviews;
    private final NotificationService notify;
    private final LibraryClosureRepository closures;
    private final PlatformSettings settings;

    public LibraryService(LibraryRepository libraries, SeatRepository seats, StaffRepository staff,
                          LibraryMediaRepository media, OwnerKycRepository kycRepo, KycService kyc,
                          FileStorageService files, ReviewService reviews, NotificationService notify,
                          LibraryClosureRepository closures, PlatformSettings settings) {
        this.libraries = libraries;
        this.seats = seats;
        this.staff = staff;
        this.media = media;
        this.kycRepo = kycRepo;
        this.kyc = kyc;
        this.files = files;
        this.reviews = reviews;
        this.notify = notify;
        this.closures = closures;
        this.settings = settings;
    }

    // ---------------- public (consumers) ----------------

    /**
     * Libraries near the user. With a search text we search ALL approved libraries by name/city/address;
     * without text we look inside radiusKm of the user's real location.
     * Libraries with no active seats are hidden - there is nothing to book there.
     */
    public List<LibraryView> nearby(Double lat, Double lng, double radiusKm, String q) {
        List<Library> found;
        if (q != null && !q.isBlank()) {
            found = libraries.search(LibraryStatus.APPROVED, q.trim());
        } else {
            if (lat == null || lng == null) throw ApiException.badRequest("lat and lng are required");
            double dLat = radiusKm / 111.0;
            double dLng = radiusKm / (111.0 * Math.max(0.1, Math.cos(Math.toRadians(lat))));
            found = libraries.findInBox(LibraryStatus.APPROVED, lat - dLat, lat + dLat, lng - dLng, lng + dLng);
        }
        Map<Long, RatingStats> ratings = reviews.stats(found.stream().map(Library::getId).toList());
        return found.stream()
                .map(l -> toView(l, lat == null || lng == null ? null
                        : GeoUtils.round1(GeoUtils.distanceKm(lat, lng, l.getLat(), l.getLng())),
                        null, ratings.getOrDefault(l.getId(), RatingStats.NONE)))
                .filter(v -> v.totalSeats() > 0)
                .filter(v -> q != null && !q.isBlank() || v.distanceKm() == null || v.distanceKm() <= radiusKm)
                .sorted(Comparator.comparing(v -> v.distanceKm() == null ? Double.MAX_VALUE : v.distanceKm()))
                .limit(50)
                .toList();
    }

    public LibraryView getPublic(Long id) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (l.getStatus() != LibraryStatus.APPROVED) throw ApiException.notFound("Library not found");
        return toView(l, null);
    }

    public List<LibraryView> viewsByIds(Collection<Long> ids) {
        return libraries.findAllById(ids).stream()
                .filter(l -> l.getStatus() == LibraryStatus.APPROVED)
                .map(l -> toView(l, null))
                .toList();
    }

    /** The owner's UPI QR image file name, for an approved library (shown to students for payment). */
    public String upiQrFileOf(Long libraryId) {
        Library l = libraries.findById(libraryId).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (l.getStatus() != LibraryStatus.APPROVED) throw ApiException.notFound("Library not found");
        return kycRepo.findByOwnerId(l.getOwnerId()).map(OwnerKyc::getUpiQrFile)
                .orElseThrow(() -> ApiException.notFound("This library has no payment QR"));
    }

    // ---------------- librarian (owner) ----------------

    public List<LibraryView> mine(Long ownerId) {
        return libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(l -> toView(l, null)).toList();
    }

    /** Rules: one library per owner, and identity documents must be submitted first. */
    public LibraryView create(Long ownerId, LibraryRequest r) {
        if (!libraries.findByOwnerIdOrderByCreatedAtDesc(ownerId).isEmpty()) {
            throw ApiException.conflict("You already have a library. Each owner can list one library - edit yours instead.");
        }
        if (!kyc.isSubmittedOrVerified(ownerId)) {
            throw ApiException.badRequest("First submit your identity verification (Aadhaar, PAN and UPI QR).");
        }
        Library l = new Library();
        l.setOwnerId(ownerId);
        apply(l, r);
        l.setStatus(LibraryStatus.PENDING);           // an admin must approve it first
        l = libraries.save(l);
        notify.toAdmins("New library to review", l.getName() + ", " + l.getCity(), "/a/approvals");
        return toView(l, null);
    }

    public LibraryView update(Long ownerId, Long id, LibraryRequest r) {
        Library l = owned(ownerId, id);
        apply(l, r);
        if (l.getStatus() == LibraryStatus.REJECTED) { // fixed after rejection -> back to the review queue
            l.setStatus(LibraryStatus.PENDING);
            l.setRejectReason(null);
        }
        return toView(libraries.save(l), null);
    }

    public LibraryView getOwned(Long ownerId, Long id) {
        return toView(owned(ownerId, id), null);
    }

    public List<SeatView> seatsOf(Long ownerId, Long libraryId) {
        owned(ownerId, libraryId);
        return seats.findByLibraryIdOrderByIdAsc(libraryId).stream()
                .map(LibraryService::seatView)
                .toList();
    }

    public static SeatView seatView(Seat s) {
        return new SeatView(s.getId(), s.getLabel(), s.getType().name(), s.getPriceMultiplier(), s.isActive(), false, s.getZone());
    }

    public List<SeatView> generateSeats(Long ownerId, Long libraryId, GenerateSeatsRequest r) {
        owned(ownerId, libraryId);
        char start = Character.toUpperCase(r.rowStart().charAt(0));
        double mult = r.priceMultiplier() == null ? 1.0 : r.priceMultiplier();
        for (int i = 0; i < r.rows(); i++) {
            char row = (char) (start + i);
            if (row > 'Z') break;
            for (int col = 1; col <= r.cols(); col++) {
                String label = row + String.valueOf(col);
                if (seats.existsByLibraryIdAndLabel(libraryId, label)) continue;   // don't duplicate
                Seat s = new Seat();
                s.setLibraryId(libraryId);
                s.setLabel(label);
                s.setType(r.type());
                s.setPriceMultiplier(mult);
                s.setZone(r.zone() == null || r.zone().isBlank() ? defaultZone(r.type()) : r.zone().trim());
                seats.save(s);
            }
        }
        return seatsOf(ownerId, libraryId);
    }

    public SeatView updateSeat(Long ownerId, Long seatId, SeatUpdateRequest r) {
        Seat s = seats.findById(seatId).orElseThrow(() -> ApiException.notFound("Seat not found"));
        owned(ownerId, s.getLibraryId());
        applySeat(s, r.active(), r.zone(), r.type(), r.priceMultiplier());
        return seatView(seats.save(s));
    }

    /** Change zone / type / price / on-off for many seats at once (all must be in the owner's library). */
    public List<SeatView> bulkUpdate(Long ownerId, Long libraryId, SeatBulkRequest r) {
        owned(ownerId, libraryId);
        List<Seat> list = seats.findAllById(r.seatIds());
        for (Seat s : list) {
            if (!s.getLibraryId().equals(libraryId)) throw ApiException.forbidden("Seat " + s.getLabel() + " is not in this library");
            applySeat(s, r.active(), r.zone(), r.type(), r.priceMultiplier());
        }
        seats.saveAll(list);
        return seatsOf(ownerId, libraryId);
    }

    /** Remove seats that have never been booked; seats with history are switched off instead. */
    public List<SeatView> deleteSeats(Long ownerId, Long libraryId, List<Long> seatIds, java.util.function.Predicate<Long> hasBookings) {
        owned(ownerId, libraryId);
        for (Seat s : seats.findAllById(seatIds)) {
            if (!s.getLibraryId().equals(libraryId)) continue;
            if (hasBookings.test(s.getId())) {
                s.setActive(false);
                seats.save(s);
            } else {
                seats.delete(s);
            }
        }
        return seatsOf(ownerId, libraryId);
    }

    private static void applySeat(Seat s, Boolean active, String zone, SeatType type, Double mult) {
        if (active != null) s.setActive(active);
        if (zone != null && !zone.isBlank()) s.setZone(zone.trim());
        if (type != null) s.setType(type);
        if (mult != null) s.setPriceMultiplier(Math.round(mult * 100) / 100.0);
    }

    private static String defaultZone(SeatType t) {
        return switch (t) {
            case CUBICLE -> "Private cubicles";
            case WOMEN -> "Women's section";
            case POWER -> "Power desks";
            default -> "Silent hall";
        };
    }

    // ---------------- desk QR check-in code ----------------

    public record CheckinCodeView(String code, String qrPayload, String libraryName) {}

    public CheckinCodeView checkinCode(Long ownerId, Long libraryId) {
        Library l = owned(ownerId, libraryId);
        if (l.getCheckinCode() == null) {
            l.setCheckinCode(CheckinCodes.newCode());
            l = libraries.save(l);
        }
        return new CheckinCodeView(l.getCheckinCode(), CheckinCodes.qrPayload(l.getId(), l.getCheckinCode()), l.getName());
    }

    /** New code = old printed posters stop working (use if someone photographed the poster). */
    public CheckinCodeView rotateCheckinCode(Long ownerId, Long libraryId) {
        Library l = owned(ownerId, libraryId);
        l.setCheckinCode(CheckinCodes.newCode());
        l = libraries.save(l);
        return new CheckinCodeView(l.getCheckinCode(), CheckinCodes.qrPayload(l.getId(), l.getCheckinCode()), l.getName());
    }

    // ---------------- closed days ----------------

    public List<ClosureView> upcomingClosures(Long libraryId) {
        return closures.findByLibraryIdAndDateGreaterThanEqualOrderByDateAsc(libraryId, LocalDate.now().toString()).stream()
                .map(c -> new ClosureView(c.getId(), c.getDate(), c.getReason())).toList();
    }

    public ClosureView addClosure(Long ownerId, Long libraryId, ClosureRequest r) {
        owned(ownerId, libraryId);
        if (LocalDate.parse(r.date()).isBefore(LocalDate.now())) throw ApiException.badRequest("Pick today or a future date");
        if (closures.findByLibraryIdAndDate(libraryId, r.date()).isPresent()) throw ApiException.conflict("Already closed on " + r.date());
        LibraryClosure c = new LibraryClosure();
        c.setLibraryId(libraryId);
        c.setDate(r.date());
        c.setReason(r.reason() == null || r.reason().isBlank() ? "Closed" : r.reason().trim());
        c = closures.save(c);
        return new ClosureView(c.getId(), c.getDate(), c.getReason());
    }

    public void deleteClosure(Long ownerId, Long closureId) {
        LibraryClosure c = closures.findById(closureId).orElseThrow(() -> ApiException.notFound("Not found"));
        owned(ownerId, c.getLibraryId());
        closures.delete(c);
    }

    /** First closed day inside [from, to], if any. */
    public Optional<LibraryClosure> closedBetween(Long libraryId, String from, String to) {
        return closures.findByLibraryIdAndDateBetween(libraryId, from, to).stream().findFirst();
    }

    // ---------------- admin: commission + ranking boost ----------------

    public LibraryView setCommission(Long id, Integer percent) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (percent != null && (percent < 0 || percent > 40)) throw ApiException.badRequest("Commission must be 0-40%");
        l.setCommissionPercent(percent);
        return toView(libraries.save(l), null);
    }

    public LibraryView setBoost(Long id, int boost) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        l.setBoost(Math.max(0, Math.min(3, boost)));
        return toView(libraries.save(l), null);
    }

    public MediaView addMedia(Long ownerId, Long libraryId, MediaKind kind, MultipartFile file) {
        owned(ownerId, libraryId);
        long count = media.countByLibraryIdAndKind(libraryId, kind);
        if (kind == MediaKind.PHOTO && count >= MAX_PHOTOS) throw ApiException.badRequest("Maximum " + MAX_PHOTOS + " photos");
        if (kind == MediaKind.TOUR_360 && count >= MAX_TOURS) throw ApiException.badRequest("Maximum " + MAX_TOURS + " 360° images");
        LibraryMedia m = new LibraryMedia();
        m.setLibraryId(libraryId);
        m.setKind(kind);
        m.setFileName(files.save(file, FileStorageService.MEDIA, false));
        m = media.save(m);
        return toMediaView(m);
    }

    public void deleteMedia(Long ownerId, Long mediaId) {
        LibraryMedia m = media.findById(mediaId).orElseThrow(() -> ApiException.notFound("Photo not found"));
        owned(ownerId, m.getLibraryId());
        media.delete(m);
        files.delete(FileStorageService.MEDIA, m.getFileName());
    }

    // ---------------- admin ----------------

    public List<LibraryView> byStatus(LibraryStatus status) {
        List<Library> list = status == null ? libraries.findAll() : libraries.findByStatusOrderByCreatedAtDesc(status);
        Map<Long, String> owners = staff.findAllById(list.stream().map(Library::getOwnerId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(StaffUser::getId, StaffUser::getName));
        return list.stream().map(l -> toView(l, null, owners.get(l.getOwnerId()))).toList();
    }

    /** Approving needs at least one seat and submitted owner documents; it also marks the documents verified. */
    public LibraryView setStatus(Long id, LibraryStatus status, String reason) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (status == LibraryStatus.APPROVED) {
            if (seats.countByLibraryIdAndActiveTrue(l.getId()) == 0) {
                throw ApiException.badRequest("This library has no seats yet. Ask the owner to add seats first.");
            }
            OwnerKyc k = kycRepo.findByOwnerId(l.getOwnerId())
                    .orElseThrow(() -> ApiException.badRequest("The owner has not submitted identity documents."));
            if (k.getStatus() == KycStatus.NOT_SUBMITTED || k.getStatus() == KycStatus.REJECTED) {
                throw ApiException.badRequest("The owner's identity documents are missing or were rejected.");
            }
            if (k.getStatus() == KycStatus.SUBMITTED) kyc.setStatus(l.getOwnerId(), KycStatus.VERIFIED, null);
        }
        l.setStatus(status);
        l.setRejectReason(status == LibraryStatus.REJECTED ? reason : null);
        l = libraries.save(l);
        switch (status) {
            case APPROVED -> notify.toLibrarian(l.getOwnerId(), "Your library is live 🎉",
                    l.getName() + " was approved. Students can now book seats.", "/o/libraries");
            case REJECTED -> notify.toLibrarian(l.getOwnerId(), "Library needs changes",
                    reason == null || reason.isBlank() ? "Please check your details and resubmit." : reason, "/o/libraries");
            case SUSPENDED -> notify.toLibrarian(l.getOwnerId(), "Library suspended",
                    l.getName() + " is hidden from students. Contact support.", "/o/libraries");
            default -> { }
        }
        return toView(l, null);
    }

    // ---------------- helpers ----------------

    /** Loads a library and makes sure it belongs to this librarian. */
    public Library owned(Long ownerId, Long id) {
        Library l = libraries.findById(id).orElseThrow(() -> ApiException.notFound("Library not found"));
        if (!l.getOwnerId().equals(ownerId)) throw ApiException.forbidden("This is not your library");
        return l;
    }

    private void apply(Library l, LibraryRequest r) {
        l.setName(r.name().trim());
        l.setDescription(r.description());
        l.setAddress(r.address().trim());
        l.setCity(r.city().trim());
        l.setLat(r.lat());
        l.setLng(r.lng());
        l.setPricePerHour(r.pricePerHour());
        l.setOpenTime(r.openTime() == null || r.openTime().isBlank() ? "06:00" : r.openTime());
        l.setCloseTime(r.closeTime() == null || r.closeTime().isBlank() ? "22:00" : r.closeTime());
        l.setOpen24x7(r.open24x7());
        l.setAmenities(r.amenities() == null ? "" : String.join(",", r.amenities()));
        l.setPhone(r.phone());
        l.setTourUrl(r.tourUrl() == null || r.tourUrl().isBlank() ? null : r.tourUrl().trim());
        l.setWeekDiscount(r.weekDiscount());
        l.setMonthDiscount(r.monthDiscount());
        l.setRules(r.rules() == null || r.rules().isBlank() ? null : r.rules().trim());
        l.setPeakPercent(r.peakPercent());
        l.setPeakSlot(r.peakSlot() == null || r.peakSlot().isBlank() ? null : r.peakSlot());
        l.setWeekendPercent(r.weekendPercent());
    }

    private MediaView toMediaView(LibraryMedia m) {
        return new MediaView(m.getId(), m.getKind().name(), "/api/media/" + m.getFileName());
    }

    private LibraryView toView(Library l, Double distanceKm) {
        return toView(l, distanceKm, null);
    }

    private LibraryView toView(Library l, Double distanceKm, String ownerName) {
        return toView(l, distanceKm, ownerName, reviews.stats(l.getId()));
    }

    private LibraryView toView(Library l, Double distanceKm, String ownerName, RatingStats rating) {
        List<String> amenities = l.getAmenities() == null || l.getAmenities().isBlank()
                ? List.of() : Arrays.asList(l.getAmenities().split(","));
        List<MediaView> mediaViews = media.findByLibraryIdOrderByIdAsc(l.getId()).stream().map(this::toMediaView).toList();
        String cover = mediaViews.stream().filter(m -> m.kind().equals("PHOTO")).map(MediaView::url).findFirst().orElse(null);
        Optional<OwnerKyc> k = kycRepo.findByOwnerId(l.getOwnerId());
        return new LibraryView(l.getId(), l.getName(), l.getDescription(), l.getAddress(), l.getCity(),
                l.getLat(), l.getLng(), l.getPricePerHour(), l.getOpenTime(), l.getCloseTime(), l.isOpen24x7(),
                amenities, l.getPhone(), l.getStatus().name(), l.getRejectReason(), distanceKm,
                seats.countByLibraryIdAndActiveTrue(l.getId()), l.getOwnerId(), ownerName,
                mediaViews, cover, l.getTourUrl(),
                k.map(OwnerKyc::getUpiId).orElse(null),
                k.map(x -> x.getUpiQrFile() != null).orElse(false),
                k.map(x -> x.getStatus().name()).orElse(KycStatus.NOT_SUBMITTED.name()),
                l.getWeekDiscount(), l.getMonthDiscount(), l.getRules(),
                rating.avg(), rating.count(),
                seats.activeTypes(l.getId()).stream().map(Enum::name).sorted().toList(),
                l.getPeakPercent(), l.getPeakSlot(), l.getWeekendPercent(), settings.commissionFor(l), l.getBoost(),
                seats.zones(l.getId()));
    }
}
