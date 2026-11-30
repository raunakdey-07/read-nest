package com.readnest.kyc;

import com.readnest.common.ApiException;
import com.readnest.files.FileStorageService;
import com.readnest.notification.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Owner submits Aadhaar + PAN + UPI QR; admin verifies or rejects. */
@Service
public class KycService {

    /** Safe view: masked Aadhaar, no file paths - only "is there a file". */
    public record KycView(Long ownerId, String status, String fullNameOnId, String aadhaarMasked, String panNumber,
                          String upiId, boolean hasAadhaarFile, boolean hasPanFile, boolean hasUpiQr,
                          boolean idFilesDeleted, String consentVersion,
                          String rejectReason, Long submittedAt, Long verifiedAt) {}

    private final OwnerKycRepository repo;
    private final FileStorageService files;
    private final NotificationService notify;

    private final boolean deleteIdFilesAfterVerify;

    public KycService(OwnerKycRepository repo, FileStorageService files, NotificationService notify,
                      @org.springframework.beans.factory.annotation.Value("${app.kyc.delete-id-files-after-verify:true}") boolean deleteIdFilesAfterVerify) {
        this.repo = repo;
        this.files = files;
        this.notify = notify;
        this.deleteIdFilesAfterVerify = deleteIdFilesAfterVerify;
    }

    public OwnerKyc entity(Long ownerId) {
        return repo.findByOwnerId(ownerId).orElseGet(() -> {
            OwnerKyc k = new OwnerKyc();
            k.setOwnerId(ownerId);
            return k;
        });
    }

    public KycView view(Long ownerId) {
        return toView(entity(ownerId));
    }

    public KycView submit(Long ownerId, String fullName, String aadhaarNumber, String panNumber, String upiId,
                          MultipartFile aadhaarFile, MultipartFile panFile, MultipartFile upiQrFile, boolean consent) {
        OwnerKyc k = entity(ownerId);
        if (!consent) throw ApiException.badRequest("Please read and accept how we use your documents");
        k.setConsentAt(System.currentTimeMillis());
        k.setConsentVersion(KycRules.CONSENT_VERSION);

        if (fullName == null || fullName.isBlank()) throw ApiException.badRequest("Enter your name exactly as on your ID");
        k.setFullNameOnId(fullName.trim());

        // Aadhaar: 12 digits. Required the first time; optional later (we only keep the last 4).
        String aadhaar = aadhaarNumber == null ? "" : aadhaarNumber.replaceAll("\\s", "");
        if (!aadhaar.isEmpty()) {
            if (!KycRules.validAadhaar(aadhaar)) throw ApiException.badRequest("Aadhaar number must be 12 digits");
            k.setAadhaarMasked(KycRules.maskAadhaar(aadhaar));
        } else if (k.getAadhaarMasked() == null) {
            throw ApiException.badRequest("Enter your Aadhaar number");
        }

        String pan = panNumber == null ? "" : panNumber.trim().toUpperCase();
        if (!KycRules.validPan(pan)) throw ApiException.badRequest("PAN must look like ABCDE1234F");
        k.setPanNumber(pan);

        String upi = upiId == null ? "" : upiId.trim();
        if (!KycRules.validUpi(upi)) throw ApiException.badRequest("UPI ID must look like name@okaxis");
        k.setUpiId(upi);

        // after a verification the ID images were deleted on purpose, so they are not required again
        boolean idsWereDeleted = k.getIdFilesDeletedAt() != null;
        k.setAadhaarFile(replace(k.getAadhaarFile(), aadhaarFile, true, idsWereDeleted ? null : "Upload a photo or PDF of your Aadhaar (masked Aadhaar is fine)"));
        k.setPanFile(replace(k.getPanFile(), panFile, true, idsWereDeleted ? null : "Upload a photo or PDF of your PAN card"));
        k.setUpiQrFile(replace(k.getUpiQrFile(), upiQrFile, false, "Upload your UPI payment QR code image"));

        k.setStatus(KycStatus.SUBMITTED);          // any change goes back to the admin for review
        k.setRejectReason(null);
        k.setSubmittedAt(System.currentTimeMillis());
        k.setVerifiedAt(null);
        k = repo.save(k);
        notify.toAdmins("Owner documents to verify", k.getFullNameOnId() + " submitted Aadhaar, PAN and UPI QR", "/a/approvals");
        return toView(k);
    }

    public KycView setStatus(Long ownerId, KycStatus status, String reason) {
        OwnerKyc k = repo.findByOwnerId(ownerId).orElseThrow(() -> ApiException.notFound("This owner has not submitted documents"));
        k.setStatus(status);
        k.setRejectReason(status == KycStatus.REJECTED ? reason : null);
        k.setVerifiedAt(status == KycStatus.VERIFIED ? System.currentTimeMillis() : null);
        if (status == KycStatus.VERIFIED && deleteIdFilesAfterVerify) {
            // data minimisation: once checked, we don't keep copies of Aadhaar/PAN (masked number + PAN text stay)
            files.delete(FileStorageService.KYC, k.getAadhaarFile());
            files.delete(FileStorageService.KYC, k.getPanFile());
            k.setAadhaarFile(null);
            k.setPanFile(null);
            k.setIdFilesDeletedAt(System.currentTimeMillis());
        }
        k = repo.save(k);
        if (status == KycStatus.VERIFIED) {
            notify.toLibrarian(ownerId, "Identity verified ✔", "Your Aadhaar, PAN and UPI QR were verified.", "/o/kyc");
        } else if (status == KycStatus.REJECTED) {
            notify.toLibrarian(ownerId, "Documents rejected", reason == null || reason.isBlank()
                    ? "Please upload clearer documents." : reason, "/o/kyc");
        }
        return toView(k);
    }

    public boolean isSubmittedOrVerified(Long ownerId) {
        return repo.findByOwnerId(ownerId)
                .map(k -> k.getStatus() == KycStatus.SUBMITTED || k.getStatus() == KycStatus.VERIFIED)
                .orElse(false);
    }

    /** Keeps the old file if no new one was sent; deletes the old file if replaced. */
    private String replace(String oldName, MultipartFile upload, boolean allowPdf, String missingMessage) {
        if (upload == null || upload.isEmpty()) {
            if (oldName == null && missingMessage != null) throw ApiException.badRequest(missingMessage);
            return oldName;
        }
        String saved = files.save(upload, FileStorageService.KYC, allowPdf);
        files.delete(FileStorageService.KYC, oldName);
        return saved;
    }

    private KycView toView(OwnerKyc k) {
        return new KycView(k.getOwnerId(), k.getStatus().name(), k.getFullNameOnId(), k.getAadhaarMasked(), k.getPanNumber(),
                k.getUpiId(), k.getAadhaarFile() != null, k.getPanFile() != null, k.getUpiQrFile() != null,
                k.getIdFilesDeletedAt() != null, k.getConsentVersion(),
                k.getRejectReason(), k.getSubmittedAt(), k.getVerifiedAt());
    }
}
