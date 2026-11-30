package com.readnest.settings;

import com.readnest.library.Library;
import org.springframework.stereotype.Service;

/** Reads and writes platform settings with safe defaults. */
@Service
public class PlatformSettings {

    public static final String COMMISSION = "commissionPercent";
    public static final String CASHBACK = "walletCashbackPercent";

    private final SettingRepository repo;

    public PlatformSettings(SettingRepository repo) {
        this.repo = repo;
    }

    public int getInt(String name, int fallback) {
        return repo.findById(name).map(s -> {
            try {
                return Integer.parseInt(s.getValue());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }).orElse(fallback);
    }

    public void setInt(String name, int value) {
        repo.save(new Setting(name, String.valueOf(value)));
    }

    /** Platform default commission (10%) unless the admin set something else. */
    public int commissionPercent() {
        return getInt(COMMISSION, 10);
    }

    /** % of a wallet payment given back as cashback (default 2%). */
    public int cashbackPercent() {
        return getInt(CASHBACK, 2);
    }

    /** The commission for one library: its own override, or the platform default. */
    public int commissionFor(Library l) {
        return l.getCommissionPercent() != null ? l.getCommissionPercent() : commissionPercent();
    }
}
