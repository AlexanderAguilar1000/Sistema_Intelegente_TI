package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

import java.util.List;

/**
 * Lista "Requiere atención" del Panel (RF-16).
 *
 * @param total cuántas alertas hay, aunque no se muestren todas
 * @param items las más urgentes, ya ordenadas
 */
public record AttentionResponse(long total, List<AttentionItemResponse> items) {}
