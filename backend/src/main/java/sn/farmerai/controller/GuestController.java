package sn.farmerai.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.config.ClientIpResolver;
import sn.farmerai.service.GuestTrackingService;

@RestController
@RequestMapping("/api/guest")
@RequiredArgsConstructor
public class GuestController {

    private final GuestTrackingService guestTrackingService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/quota")
    public ResponseEntity<GuestTrackingService.QuotaStatus> verifierQuota(
            @RequestParam("deviceId") String deviceId,
            @RequestParam(value = "type", defaultValue = "QUESTION_CHAT") String type,
            HttpServletRequest request) {

        String clientIp = clientIpResolver.resolveClientIp(request);
        GuestTrackingService.TypeEssai typeEssai = "DIAGNOSTIC_PHOTO".equalsIgnoreCase(type)
                ? GuestTrackingService.TypeEssai.DIAGNOSTIC_PHOTO
                : GuestTrackingService.TypeEssai.QUESTION_CHAT;

        GuestTrackingService.QuotaStatus status = guestTrackingService.verifierQuota(deviceId, clientIp, typeEssai);
        return ResponseEntity.ok(status);
    }
}
