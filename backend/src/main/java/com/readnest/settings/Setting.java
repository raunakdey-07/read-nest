package com.readnest.settings;

import jakarta.persistence.*;

/** A platform-wide setting as key/value text. Stored in SQLite, table "settings". */
@Entity
@Table(name = "settings")
public class Setting {

    @Id
    private String name;               // e.g. "commissionPercent"
    private String value;

    public Setting() {}

    public Setting(String name, String value) {
        this.name = name;
        this.value = value;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}
