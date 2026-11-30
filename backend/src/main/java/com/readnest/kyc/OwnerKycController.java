package com.readnest.kyc;

import com.readnest.common.AuthUser;
import com.readnest.kyc.KycService.KycView;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Librarian: see and submit my verification documents. Files arrive as multipart/form-data. */
@RestController
@RequestMapping("/api/owner/kyc")
public class OwnerKycController {

    private final KycService kyc;

    public OwnerKycController(KycService kyc) {
        this.kyc = kyc;
    }

    @GetMapping
    public KycView mine(@AuthenticationPrincipal AuthUser me) {
        return kyc.view(me.staffId());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public KycView submit(@AuthenticationPrincipal AuthUser me,
                          @RequestParam String fullName,
                          @RequestParam(required = false) String aadhaarNumber,
                          @RequestParam String panNumber,
                          @RequestParam String upiId,
                          @RequestParam(required = false) MultipartFile aadhaarFile,
                          @RequestParam(required = false) MultipartFile panFile,
                          @RequestParam(required = false) MultipartFile upiQrFile,
                          @RequestParam(defaultValue = "false") boolean consent) {
        return kyc.submit(me.staffId(), fullName, aadhaarNumber, panNumber, upiId, aadhaarFile, panFile, upiQrFile, consent);
    }
}
