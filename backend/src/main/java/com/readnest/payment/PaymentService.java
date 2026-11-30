package com.readnest.payment;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.booking.SeatHoldRepository;
import com.readnest.common.ApiException;
import com.readnest.common.AuthUser;
import com.readnest.library.LibraryRepository;
import com.readnest.notification.NotificationService;
import com.readnest.wallet.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Online payments with Razorpay, for two things:
 *  - paying for a booking (payment mode ONLINE)
 *  - adding money to the wallet
 * Flow: server creates an order -> browser opens Razorpay Checkout -> browser sends back the signature ->
 * server VERIFIES it -> only then the booking is marked paid / the wallet is credited.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    /** An online booking that is never paid releases its seat after this many minutes. */
    public static final int HOLD_MINUTES = 20;

    public record CheckoutView(String keyId, String orderId, int amountPaise, String currency, String name,
                               String description, String prefillName, String prefillEmail, boolean testMode) {}

    public record ConfigView(boolean enabled, boolean testMode, String keyId, int holdMinutes) {}

    public record VerifyRequest(String orderId, String paymentId, String signature) {}

    public record VerifyResult(String purpose, Long bookingId, int amount, int walletBalance) {}

    private final RazorpayClient razorpay;
    private final PaymentOrderRepository orders;
    private final BookingRepository bookings;
    private final LibraryRepository libraries;
    private final SeatHoldRepository holds;
    private final WalletService wallet;
    private final NotificationService notify;

    public PaymentService(RazorpayClient razorpay, PaymentOrderRepository orders, BookingRepository bookings,
                          LibraryRepository libraries, SeatHoldRepository holds, WalletService wallet,
                          NotificationService notify) {
        this.razorpay = razorpay;
        this.orders = orders;
        this.bookings = bookings;
        this.libraries = libraries;
        this.holds = holds;
        this.wallet = wallet;
        this.notify = notify;
    }

    public ConfigView config() {
        return new ConfigView(razorpay.enabled(), razorpay.testMode(), razorpay.enabled() ? razorpay.keyId() : null, HOLD_MINUTES);
    }

    public CheckoutView forBooking(AuthUser me, Long bookingId) {
        Booking b = bookings.findById(bookingId).filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Booking not found"));
        if (b.isPaid()) throw ApiException.badRequest("This booking is already paid");
        if (b.getStatus() != BookingStatus.CONFIRMED) throw ApiException.badRequest("This booking can't be paid any more");
        if (!"ONLINE".equals(b.getPaymentMode())) throw ApiException.badRequest("This booking is not set to online payment");
        String lib = libraries.findById(b.getLibraryId()).map(l -> l.getName()).orElse("Library");
        String orderId = razorpay.createOrder(b.getAmount() * 100, b.getCode(),
                Map.of("bookingCode", b.getCode(), "purpose", "BOOKING"));
        save(orderId, "BOOKING", b.getId(), me.id(), b.getAmount());
        b.setRazorpayOrderId(orderId);
        bookings.save(b);
        return checkout(me, orderId, b.getAmount(), lib + " · seat " + b.getSeatLabel());
    }

    public CheckoutView forWallet(AuthUser me, int amount) {
        if (amount < 10 || amount > WalletService.MAX_TOPUP) throw ApiException.badRequest("Add between ₹10 and ₹" + WalletService.MAX_TOPUP);
        if (wallet.balance(me.id()) + amount > WalletService.MAX_BALANCE) throw ApiException.badRequest("Wallet can hold at most ₹" + WalletService.MAX_BALANCE);
        String orderId = razorpay.createOrder(amount * 100, "wallet-" + System.currentTimeMillis(),
                Map.of("purpose", "WALLET"));
        save(orderId, "WALLET", null, me.id(), amount);
        return checkout(me, orderId, amount, "Add money to ReadNest wallet");
    }

    /** Called by the browser after Checkout succeeds. Safe to call twice (idempotent). */
    @Transactional
    public VerifyResult verify(AuthUser me, VerifyRequest r) {
        PaymentOrder o = orders.findByRazorpayOrderId(r.orderId())
                .filter(x -> x.getConsumerId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Payment not found"));
        if (!razorpay.verifyPayment(r.orderId(), r.paymentId(), r.signature())) {
            log.warn("Payment signature check FAILED for order {}", r.orderId());
            throw ApiException.badRequest("We couldn't confirm this payment. If money was taken, it will be refunded by Razorpay.");
        }
        markPaid(o, r.paymentId());
        return new VerifyResult(o.getPurpose(), o.getBookingId(), o.getAmount(), wallet.balance(me.id()));
    }

    /** Razorpay calls this server directly (needs a public HTTPS address). Covers students who close the tab after paying. */
    @Transactional
    public void webhook(String rawBody, String signature, String orderId, String paymentId) {
        if (!razorpay.verifyWebhook(rawBody, signature)) throw ApiException.forbidden("Bad webhook signature");
        orders.findByRazorpayOrderId(orderId).ifPresent(o -> markPaid(o, paymentId));
    }

    private void markPaid(PaymentOrder o, String paymentId) {
        if ("PAID".equals(o.getStatus())) return;              // already done
        o.setStatus("PAID");
        o.setRazorpayPaymentId(paymentId);
        o.setPaidAt(System.currentTimeMillis());
        orders.save(o);
        if ("WALLET".equals(o.getPurpose())) {
            wallet.credit(o.getConsumerId(), o.getAmount(), "TOPUP", "Added money (Razorpay " + paymentId + ")", null);
            return;
        }
        Booking b = bookings.findById(o.getBookingId()).orElse(null);
        if (b == null) return;
        if (b.getStatus() == BookingStatus.CANCELLED) {
            // paid after the seat was released: record the refund so admin sends the money back
            b.setRefundAmount(o.getAmount());
            bookings.save(b);
            log.warn("Booking {} was paid after it expired; refund recorded", b.getCode());
            return;
        }
        b.setPaid(true);
        b.setPaidAt(System.currentTimeMillis());
        b.setRazorpayPaymentId(paymentId);
        bookings.save(b);
        notify.toConsumer(b.getConsumerId(), "Payment received ₹" + b.getAmount(), "Booking " + b.getCode() + " is paid online.", "/c/bookings/" + b.getId());
    }

    /** Online bookings not paid within HOLD_MINUTES free their seat. Run every 5 minutes by config.ScheduledJobs. */
    @Transactional
    public void expireUnpaidOnlineBookings() {
        long cutoff = System.currentTimeMillis() - HOLD_MINUTES * 60_000L;
        for (Booking b : bookings.findByPaymentModeAndPaidFalseAndStatusAndCreatedAtLessThan("ONLINE", BookingStatus.CONFIRMED, cutoff)) {
            b.setStatus(BookingStatus.CANCELLED);
            b.setCancelledAt(System.currentTimeMillis());
            b.setCommission(0);
            bookings.save(b);
            holds.releaseBooking(b.getId());
            notify.toConsumer(b.getConsumerId(), "Booking released", "Seat " + b.getSeatLabel() + " was released because the online payment wasn't completed.", "/c/bookings/" + b.getId());
        }
    }

    private void save(String orderId, String purpose, Long bookingId, String consumerId, int amount) {
        PaymentOrder o = new PaymentOrder();
        o.setRazorpayOrderId(orderId);
        o.setPurpose(purpose);
        o.setBookingId(bookingId);
        o.setConsumerId(consumerId);
        o.setAmount(amount);
        orders.save(o);
    }

    private CheckoutView checkout(AuthUser me, String orderId, int amount, String description) {
        return new CheckoutView(razorpay.keyId(), orderId, amount * 100, "INR", "ReadNest", description, me.name(), me.email(), razorpay.testMode());
    }
}
