package com.readnest.common;

/** The three kinds of people who use ReadNest. The app's whole interface changes based on this. */
public enum Role {
    CONSUMER,   // normal user / student  -> stored in MongoDB
    LIBRARIAN,  // library owner          -> stored in SQLite
    ADMIN       // platform admin         -> stored in SQLite
}
