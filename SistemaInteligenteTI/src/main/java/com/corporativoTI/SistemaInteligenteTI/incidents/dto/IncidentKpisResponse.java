package com.corporativoTI.SistemaInteligenteTI.incidents.dto;

/** Indicadores de volumen: sus campos dependen del rol del usuario activo (RF-15). */
public sealed interface IncidentKpisResponse
        permits SupervisorKpisResponse, TechnicianKpisResponse {}
