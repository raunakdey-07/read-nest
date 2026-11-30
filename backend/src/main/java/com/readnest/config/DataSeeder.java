package com.readnest.config;

import com.readnest.booking.BookingRepository;
import com.readnest.common.Role;
import com.readnest.consumer.Consumer;
import com.readnest.consumer.ConsumerRepository;
import com.readnest.kyc.KycStatus;
import com.readnest.kyc.OwnerKyc;
import com.readnest.kyc.OwnerKycRepository;
import com.readnest.library.*;
import com.readnest.offer.Coupon;
import com.readnest.offer.CouponRepository;
import com.readnest.review.Review;
import com.readnest.review.ReviewRepository;
import com.readnest.staff.StaffRepository;
import com.readnest.staff.StaffUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Runs once at startup. If the databases are empty it creates:
 *  - 3 starting users you log in with: admin + librarian (SQLite) and a student (MongoDB).
 *    The demo librarian starts with NO library, so you can try the full owner journey:
 *    verify identity -> register library -> photos -> seats -> admin approval.
 *  - 3 sample owners, each with ONE library (one library per owner), so students see something nearby.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final StaffRepository staff;
    private final ConsumerRepository consumers;
    private final LibraryRepository libraries;
    private final SeatRepository seats;
    private final OwnerKycRepository kycRepo;
    private final CouponRepository coupons;
    private final ReviewRepository reviews;
    private final BookingRepository bookings;
    private final PasswordEncoder encoder;
    private final double baseLat;
    private final double baseLng;
    private final boolean sampleLibraries;
    private final boolean prod;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;

    public DataSeeder(StaffRepository staff, ConsumerRepository consumers, LibraryRepository libraries,
                      SeatRepository seats, OwnerKycRepository kycRepo, CouponRepository coupons,
                      ReviewRepository reviews, BookingRepository bookings, PasswordEncoder encoder,
                      @Value("${app.seed.lat}") double baseLat, @Value("${app.seed.lng}") double baseLng,
                      @Value("${app.seed.sample-libraries:false}") boolean sampleLibraries,
                      @Value("${app.env:dev}") String env,
                      @Value("${app.bootstrap.admin-email:}") String adminEmail,
                      @Value("${app.bootstrap.admin-password:}") String adminPassword,
                      @Value("${app.bootstrap.admin-name:ReadNest Admin}") String adminName) {
        this.prod = ProductionChecks.isProd(env);
        this.adminEmail = adminEmail == null ? "" : adminEmail.trim().toLowerCase();
        this.adminPassword = adminPassword;
        this.adminName = adminName;
        this.sampleLibraries = sampleLibraries && !prod;   // never demo libraries on a real server
        this.staff = staff;
        this.consumers = consumers;
        this.libraries = libraries;
        this.seats = seats;
        this.kycRepo = kycRepo;
        this.coupons = coupons;
        this.reviews = reviews;
        this.bookings = bookings;
        this.encoder = encoder;
        this.baseLat = baseLat;
        this.baseLng = baseLng;
    }

    @Override
    public void run(String... args) {
        int fixed = bookings.backfillEndDate();
        if (fixed > 0) log.info("Gave {} older bookings an end date (day / week / month passes)", fixed);
        if (prod) {
            seedProduction();
            return;
        }
        if (staff.count() == 0) {
            staff.save(staffUser("Platform Admin", "admin@readnest.local", "Admin@123", Role.ADMIN));
            staff.save(staffUser("Demo Librarian", "owner@readnest.local", "Owner@123", Role.LIBRARIAN));
            log.info("Seeded admin + librarian into SQLite");
        }
        if (consumers.count() == 0) {
            Consumer c = new Consumer();
            c.setName("Demo Student");
            c.setEmail("student@readnest.local");
            c.setPasswordHash(encoder.encode("Student@123"));
            c.setCity("Kolkata");
            c.setLat(baseLat);
            c.setLng(baseLng);
            consumers.save(c);
            log.info("Seeded consumer into MongoDB");
        }
        if (sampleLibraries && libraries.count() == 0) {   // demo libraries only when switched on
            sample("Anita Sen", "owner2@readnest.local", "The Reading Room", 0.010, 0.012, 60,
                    "wifi,ac,power,silent,locker", LibraryStatus.APPROVED, true);
            sample("Faisal Ahmed", "owner3@readnest.local", "Silent Shelf Study Hub", -0.018, 0.006, 35,
                    "wifi,silent,water,cctv", LibraryStatus.APPROVED, false);
            sample("Neha Ghosh", "owner4@readnest.local", "Night Owl 24x7 Library", 0.004, -0.021, 50,
                    "wifi,ac,power,coffee,cctv", LibraryStatus.APPROVED, true);
            log.info("Seeded sample libraries around {}, {}", baseLat, baseLng);
        }
        log.info("""

                 ===== ReadNest demo accounts =====
                 ADMIN     admin@readnest.local   / Admin@123    (SQLite)
                 LIBRARIAN owner@readnest.local   / Owner@123    (SQLite, no library yet)
                 CONSUMER  student@readnest.local / Student@123  (MongoDB)
                 Sample owners: owner2/owner3/owner4@readnest.local / Owner@123
                 ==================================""");
    }

    /**
     * Real server (APP_ENV=prod): no demo accounts. The first admin comes from ADMIN_EMAIL / ADMIN_PASSWORD,
     * and the server refuses to start if a demo login with its well-known password exists in the database.
     */
    private void seedProduction() {
        for (String[] demo : ProductionChecks.DEMO_LOGINS) {
            staff.findByEmail(demo[0]).ifPresent(u -> {
                if (encoder.matches(demo[1], u.getPasswordHash()))
                    throw new IllegalStateException("Demo account " + demo[0] + " still has its demo password. "
                            + "Do not copy your laptop's database to the server, or delete that account first.");
            });
        }
        consumers.findByEmail("student@readnest.local").ifPresent(c -> {
            if (encoder.matches("Student@123", c.getPasswordHash()))
                throw new IllegalStateException("Demo account student@readnest.local still has its demo password.");
        });
        if (staff.countByRole(Role.ADMIN) > 0) return;
        if (adminEmail.isBlank()) {
            log.warn("No admin account yet. Set ADMIN_EMAIL and ADMIN_PASSWORD and restart to create the first admin.");
            return;
        }
        String problem = ProductionChecks.adminPasswordProblem(adminPassword);
        if (problem != null) throw new IllegalStateException(problem);
        try {
            staff.save(staffUser(adminName, adminEmail, adminPassword, Role.ADMIN));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            log.info("First admin was just created by another server");
            return;
        }
        log.info("Created the first admin account {} (from ADMIN_EMAIL). You can remove ADMIN_PASSWORD from the settings now.", adminEmail);
    }

    private StaffUser staffUser(String name, String email, String password, Role role) {
        StaffUser u = new StaffUser();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(role);
        u.setCity("Kolkata");
        return u;
    }

    /** One sample owner (with verified sample KYC, no files) + their one library + seats. */
    private void sample(String ownerName, String email, String libName, double dLat, double dLng, int price,
                        String amenities, LibraryStatus status, boolean withCubicles) {
        StaffUser owner = staff.findByEmail(email)
                .orElseGet(() -> staff.save(staffUser(ownerName, email, "Owner@123", Role.LIBRARIAN)));

        OwnerKyc k = new OwnerKyc();
        k.setOwnerId(owner.getId());
        k.setFullNameOnId(ownerName);
        k.setAadhaarMasked("XXXX XXXX 0000");
        k.setPanNumber("ABCDE1234F");
        k.setUpiId(email.split("@")[0] + "@okaxis");
        k.setStatus(KycStatus.VERIFIED);
        k.setSubmittedAt(System.currentTimeMillis());
        k.setVerifiedAt(System.currentTimeMillis());
        kycRepo.save(k);

        Library l = new Library();
        l.setOwnerId(owner.getId());
        l.setName(libName);
        l.setDescription("Sample library created by the seeder. A calm study space with comfortable desks and strict silence rules.");
        l.setAddress("Near city centre");
        l.setCity("Kolkata");
        l.setLat(baseLat + dLat);
        l.setLng(baseLng + dLng);
        l.setPricePerHour(price);
        l.setAmenities(amenities);
        l.setOpen24x7(libName.contains("24x7"));
        l.setPhone("+91 98300 00000");
        l.setStatus(status);
        if (withCubicles) {               // show off peak + weekend pricing on two of the samples
            l.setPeakPercent(10);
            l.setPeakSlot("EVENING");
            l.setWeekendPercent(5);
        }
        l.setRules("""
                Keep phones on silent
                No food at the desks (tea corner is fine)
                Carry your booking QR or code
                Seats are released 30 minutes after the slot starts if you don't check in""");
        l = libraries.save(l);

        Coupon c = new Coupon();
        c.setLibraryId(l.getId());
        c.setCode(withCubicles ? "EXAM20" : "FIRST10");
        c.setTitle(withCubicles ? "Exam season - 20% off" : "First visit - 10% off");
        c.setPercent(withCubicles ? 20 : 10);
        c.setMaxDiscount(withCubicles ? 300 : 100);
        coupons.save(c);

        // a few sample reviews in MongoDB (negative booking ids = "sample", never clash with real bookings)
        String[][] sampleReviews = {
                {"Riya", "5", "Very quiet and the AC works well. Perfect for UPSC prep."},
                {"Arjun", "4", "Good wifi, clean desks. Gets busy in the evening."},
                {"Sneha", "4", "Friendly staff and lockers are handy."}};
        for (int i = 0; i < sampleReviews.length; i++) {
            long fakeBookingId = -(l.getId() * 10 + i);
            if (reviews.existsByBookingId(fakeBookingId)) continue;
            Review r = new Review();
            r.setLibraryId(l.getId());
            r.setBookingId(fakeBookingId);
            r.setConsumerId("sample");
            r.setConsumerName(sampleReviews[i][0]);
            r.setRating(Integer.parseInt(sampleReviews[i][1]) - (withCubicles ? 0 : i % 2));
            r.setText(sampleReviews[i][2]);
            reviews.save(r);
        }

        for (char row = 'A'; row <= 'D'; row++) {
            for (int col = 1; col <= 6; col++) {
                Seat s = new Seat();
                s.setLibraryId(l.getId());
                s.setLabel(row + String.valueOf(col));
                s.setType(col == 1 || col == 6 ? SeatType.POWER : SeatType.STANDARD);
                s.setPriceMultiplier(col == 1 || col == 6 ? 1.1 : 1.0);
                s.setZone(row <= 'B' ? "Silent hall" : "Reading room");
                seats.save(s);
            }
        }
        if (!withCubicles) {                       // a women-only row
            for (int col = 1; col <= 4; col++) {
                Seat s = new Seat();
                s.setLibraryId(l.getId());
                s.setLabel("W" + col);
                s.setType(SeatType.WOMEN);
                s.setPriceMultiplier(1.0);
                s.setZone("Women's section");
                seats.save(s);
            }
        }
        if (withCubicles) {
            for (int col = 1; col <= 4; col++) {
                Seat s = new Seat();
                s.setLibraryId(l.getId());
                s.setLabel("E" + col);
                s.setType(SeatType.CUBICLE);
                s.setPriceMultiplier(1.5);
                s.setZone("Private cubicles");
                seats.save(s);
            }
        }
    }
}
