package sn.farmerai.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.farmerai.dto.AdminStatsDto.GlobalStatsResponse;
import sn.farmerai.service.AdminStatsService;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminStatsService adminStatsService;

    @GetMapping("/stats")
    public ResponseEntity<GlobalStatsResponse> getStatistiques(
            @RequestParam(value = "period", defaultValue = "30") int period) {

        GlobalStatsResponse stats = adminStatsService.genererStatistiques(period);
        return ResponseEntity.ok(stats);
    }
}
