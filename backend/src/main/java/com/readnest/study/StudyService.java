package com.readnest.study;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.common.ApiException;
import com.readnest.consumer.Consumer;
import com.readnest.consumer.ConsumerRepository;
import com.readnest.review.ReviewRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Focus timer log, daily goal, streak and achievements. Reads MongoDB (sessions, reviews) and SQLite (bookings). */
@Service
public class StudyService {

    public record DayMinutes(String date, int minutes) {}

    public record Achievement(String key, String title, String detail, String icon, boolean unlocked) {}

    public record StudyView(int goalMinutes, int todayMinutes, int streakDays, int totalMinutes, int totalSessions,
                            List<DayMinutes> week, List<StudySession> recent, List<Achievement> achievements) {}

    private final StudySessionRepository sessions;
    private final ConsumerRepository consumers;
    private final BookingRepository bookings;
    private final ReviewRepository reviews;

    public StudyService(StudySessionRepository sessions, ConsumerRepository consumers, BookingRepository bookings,
                        ReviewRepository reviews) {
        this.sessions = sessions;
        this.consumers = consumers;
        this.bookings = bookings;
        this.reviews = reviews;
    }

    public StudyView view(String consumerId) {
        Consumer c = consumers.findById(consumerId).orElseThrow(() -> ApiException.notFound("Student not found"));
        List<StudySession> all = sessions.findByConsumerId(consumerId);
        Map<String, Integer> byDay = all.stream().collect(Collectors.groupingBy(StudySession::getDate,
                Collectors.summingInt(StudySession::getMinutes)));
        LocalDate today = LocalDate.now();

        List<DayMinutes> week = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String d = today.minusDays(i).toString();
            week.add(new DayMinutes(d, byDay.getOrDefault(d, 0)));
        }
        // streak: consecutive days with any study, counting back from today (or yesterday if today is empty)
        int streak = 0;
        LocalDate d = byDay.containsKey(today.toString()) ? today : today.minusDays(1);
        while (byDay.containsKey(d.toString())) {
            streak++;
            d = d.minusDays(1);
        }
        int total = all.stream().mapToInt(StudySession::getMinutes).sum();
        List<Booking> myBookings = bookings.findByConsumerIdOrderByCreatedAtDesc(consumerId);
        return new StudyView(c.getDailyGoalMinutes(), byDay.getOrDefault(today.toString(), 0), streak, total, all.size(),
                week, sessions.findTop10ByConsumerIdOrderByCreatedAtDesc(consumerId),
                achievements(consumerId, myBookings, total, streak, byDay, c.getDailyGoalMinutes()));
    }

    public StudyView log(String consumerId, int minutes, String label) {
        if (minutes < 1 || minutes > 600) throw ApiException.badRequest("A session is 1 to 600 minutes");
        StudySession s = new StudySession();
        s.setConsumerId(consumerId);
        s.setMinutes(minutes);
        s.setLabel(label == null || label.isBlank() ? "Focus" : label.trim());
        s.setDate(LocalDate.now().toString());
        sessions.save(s);
        return view(consumerId);
    }

    public StudyView setGoal(String consumerId, int minutes) {
        if (minutes < 15 || minutes > 960) throw ApiException.badRequest("Goal must be 15 minutes to 16 hours");
        Consumer c = consumers.findById(consumerId).orElseThrow(() -> ApiException.notFound("Student not found"));
        c.setDailyGoalMinutes(minutes);
        consumers.save(c);
        return view(consumerId);
    }

    private List<Achievement> achievements(String consumerId, List<Booking> list, int totalMinutes, int streak,
                                           Map<String, Integer> byDay, int goal) {
        long visits = list.stream().filter(b -> b.getStatus() == BookingStatus.CHECKED_IN || b.getStatus() == BookingStatus.COMPLETED).count();
        boolean pass = list.stream().anyMatch(b -> b.getDays() >= 7 && b.getStatus() != BookingStatus.CANCELLED);
        boolean early = list.stream().anyMatch(b -> b.getSlot().name().equals("MORNING") && b.getStatus() != BookingStatus.CANCELLED);
        boolean goalHit = byDay.values().stream().anyMatch(m -> m >= goal);
        long libs = list.stream().filter(b -> b.getStatus() != BookingStatus.CANCELLED).map(Booking::getLibraryId).distinct().count();
        boolean reviewed = !reviews.findByConsumerId(consumerId).isEmpty();
        return List.of(
                new Achievement("first-booking", "First seat", "Book your first seat", "cal", !list.isEmpty()),
                new Achievement("first-visit", "Showed up", "Check in at a library", "check", visits >= 1),
                new Achievement("regular", "Regular", "Check in 10 times", "award", visits >= 10),
                new Achievement("early-bird", "Early bird", "Book a morning slot", "sun", early),
                new Achievement("committed", "Committed", "Buy a 7 or 30-day pass", "flame", pass),
                new Achievement("explorer", "Explorer", "Study at 3 different libraries", "nav", libs >= 3),
                new Achievement("critic", "Helpful critic", "Write a review", "star", reviewed),
                new Achievement("focus-10h", "Deep focus", "Log 10 hours on the timer", "clock", totalMinutes >= 600),
                new Achievement("goal", "Goal crusher", "Hit your daily goal", "zap", goalHit),
                new Achievement("streak-7", "7-day streak", "Study 7 days in a row", "flame", streak >= 7));
    }
}
