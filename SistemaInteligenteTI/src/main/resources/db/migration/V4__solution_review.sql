-- Revisión del supervisor antes de indexar la solución (RF-13, decisión D23, T-66).
-- La solución de un incidente resuelto nace PENDING_REVIEW y solo entra al histórico vectorial
-- (INDEXED) cuando el supervisor la aprueba; también puede rechazarla (REJECTED).
-- `indexed` se conserva y debe ser siempre coherente con `knowledge_status`.

ALTER TABLE incidents
    ADD COLUMN knowledge_status VARCHAR(20);

-- Incidentes resueltos ya existentes: los indexados se asumen aprobados y el resto queda por revisar.
UPDATE incidents
SET knowledge_status = CASE WHEN indexed THEN 'INDEXED' ELSE 'PENDING_REVIEW' END
WHERE status = 'RESOLVED';

ALTER TABLE incidents
    ADD CONSTRAINT incidents_knowledge_status_valid CHECK (
        knowledge_status IS NULL
        OR knowledge_status IN ('PENDING_REVIEW', 'INDEXED', 'REJECTED')
    ),
    -- Obligatorio solo en Resuelto; en cualquier otro estado es nulo (RF-13).
    ADD CONSTRAINT incidents_knowledge_status_matches_status CHECK (
        (status = 'RESOLVED' AND knowledge_status IS NOT NULL)
        OR (status <> 'RESOLVED' AND knowledge_status IS NULL)
    ),
    -- indexed = true si y solo si la solución está INDEXED (RF-13).
    ADD CONSTRAINT incidents_indexed_matches_knowledge_status CHECK (
        (indexed = TRUE AND knowledge_status = 'INDEXED')
        OR (indexed = FALSE AND knowledge_status IS DISTINCT FROM 'INDEXED')
    );

COMMENT ON COLUMN incidents.knowledge_status IS 'Revisión de la solución del incidente resuelto: PENDING_REVIEW, INDEXED o REJECTED; nulo si no está Resuelto (RF-13).';

-- Filtro de soluciones por revisar (RF-8, RF-16).
CREATE INDEX idx_incidents_knowledge_status ON incidents (knowledge_status);

-- La auditoría admite el rechazo de una solución (RNF-6).
ALTER TABLE incident_events DROP CONSTRAINT incident_events_action_valid;
ALTER TABLE incident_events
    ADD CONSTRAINT incident_events_action_valid CHECK (
        action IN (
            'CREATED', 'AI_CLASSIFIED', 'CLASSIFICATION_FAILED', 'CLASSIFICATION_RETRIED',
            'MANUALLY_CLASSIFIED', 'ASSIGNED', 'REASSIGNED', 'UNASSIGNED_BY_AREA_CHANGE',
            'STARTED', 'ANALYSIS_REQUESTED', 'ANALYSIS_FAILED', 'RESOLVED',
            'CLOSED_WITHOUT_SOLUTION', 'INDEXED', 'INDEXING_FAILED', 'SOLUTION_REJECTED'
        )
    );
