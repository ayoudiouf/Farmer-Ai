package sn.farmerai.dto;

import java.time.LocalDateTime;

public class DiagnosticDtos {

    public record DiagnosticResponseDto(
            Long id,
            String cultureConcernee,
            String maladieDetectee,
            Double indiceConfiance,
            String recommandation,
            String photoEndpoint,
            LocalDateTime dateAnalyse
    ) {}
}
