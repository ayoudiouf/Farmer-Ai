package sn.farmerai.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.farmerai.config.ClientIpResolver;
import sn.farmerai.service.TrafficTrackingService;

import java.util.Map;

@RestController
@RequestMapping("/api/tracking")
@RequiredArgsConstructor
public class TrafficTrackingController {

    private final TrafficTrackingService trafficTrackingService;
    private final ClientIpResolver clientIpResolver;

    public record PageViewRequest(
            @NotBlank String visitorId,
            @NotBlank String path
    ) {}

    @PostMapping("/page-view")
    public ResponseEntity<?> enregistrerVue(
            @Valid @RequestBody PageViewRequest req,
            HttpServletRequest request) {

        String clientIp = clientIpResolver.resolveClientIp(request);
        trafficTrackingService.enregistrerVue(req.visitorId(), req.path(), clientIp);

        return ResponseEntity.ok(Map.of("status", "ok"));
    }
}
