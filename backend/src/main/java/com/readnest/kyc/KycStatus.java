package com.readnest.kyc;

/** Owner identity verification: owner submits documents, admin verifies them. */
public enum KycStatus {
    NOT_SUBMITTED, SUBMITTED, VERIFIED, REJECTED
}
