package com.readnest.kyc;

import jakarta.persistence.*;

/**
 * A library owner's identity + payment details. One row per owner (SQLite table "owner_kyc").
 * We store only the LAST 4 digits of Aadhaar (masked), never the full number.
 * File columns hold names of files saved in backend/uploads/kyc.
 */
@Entity
@Table(name = "owner_kyc")
public class OwnerKyc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long ownerId;

    private String fullNameOnId;
    private String aadhaarMasked;     // "XXXX XXXX 1234"
    private String aadhaarFile;
    @Convert(converter = com.readnest.crypto.EncryptedString.class)
    private String panNumber;         // "ABCDE1234F" - stored encrypted (AES-256-GCM, KYC_ENCRYPTION_KEY)
    private String panFile;
    private String upiId;             // "library@okaxis"
    private String upiQrFile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private KycStatus status = KycStatus.NOT_SUBMITTED;

    private String rejectReason;
    private Long submittedAt;
    private Long verifiedAt;
    private Long consentAt;           // when the owner agreed to the data-use consent
    private String consentVersion;    // which version of the consent text
    private Long idFilesDeletedAt;    // Aadhaar/PAN images are deleted after verification

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getFullNameOnId() { return fullNameOnId; }
    public void setFullNameOnId(String fullNameOnId) { this.fullNameOnId = fullNameOnId; }
    public String getAadhaarMasked() { return aadhaarMasked; }
    public void setAadhaarMasked(String aadhaarMasked) { this.aadhaarMasked = aadhaarMasked; }
    public String getAadhaarFile() { return aadhaarFile; }
    public void setAadhaarFile(String aadhaarFile) { this.aadhaarFile = aadhaarFile; }
    public String getPanNumber() { return panNumber; }
    public void setPanNumber(String panNumber) { this.panNumber = panNumber; }
    public String getPanFile() { return panFile; }
    public void setPanFile(String panFile) { this.panFile = panFile; }
    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }
    public String getUpiQrFile() { return upiQrFile; }
    public void setUpiQrFile(String upiQrFile) { this.upiQrFile = upiQrFile; }
    public KycStatus getStatus() { return status; }
    public void setStatus(KycStatus status) { this.status = status; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }
    public Long getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Long submittedAt) { this.submittedAt = submittedAt; }
    public Long getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Long verifiedAt) { this.verifiedAt = verifiedAt; }
    public Long getConsentAt() { return consentAt; }
    public void setConsentAt(Long consentAt) { this.consentAt = consentAt; }
    public String getConsentVersion() { return consentVersion; }
    public void setConsentVersion(String consentVersion) { this.consentVersion = consentVersion; }
    public Long getIdFilesDeletedAt() { return idFilesDeletedAt; }
    public void setIdFilesDeletedAt(Long idFilesDeletedAt) { this.idFilesDeletedAt = idFilesDeletedAt; }
}
