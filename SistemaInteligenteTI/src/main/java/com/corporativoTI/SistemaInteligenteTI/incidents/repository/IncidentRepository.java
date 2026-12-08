package com.corporativoTI.SistemaInteligenteTI.incidents.repository;

import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface IncidentRepository
        extends JpaRepository<Incident, Long>, JpaSpecificationExecutor<Incident> {

    /**
     * Condición de "Requiere atención" (RF-16): pendientes de clasificación, y Registrados o
     * Asignados cuya espera empezó antes del límite de su prioridad.
     */
    //claro tiene si el incidente tiene registrado la prioridad , pero no se ha aasignado a nadie en cierta cantidad 
    //de tiempo eso también sale en una lista para que el supervisor  cuando ingrese tenga esta información y realize lo urgente
    String NEEDS_ATTENTION =
            """
            i.classificationStatus = PENDING
            or (i.status = REGISTERED
                and ((i.priority = HIGH and i.createdAt < :highLimit)
                    or (i.priority = MEDIUM and i.createdAt < :mediumLimit)
                    or (i.priority = LOW and i.createdAt < :lowLimit)))
            or (i.status = ASSIGNED
                and ((i.priority = HIGH and i.assignedAt < :highLimit)
                    or (i.priority = MEDIUM and i.assignedAt < :mediumLimit)
                    or (i.priority = LOW and i.assignedAt < :lowLimit)))
            """;

    /**
     * Incidentes que requieren atención, ordenados por prioridad (los pendientes, al final) y
     * después por mayor espera. La página limita cuántos se cargan y trae además el total.
     *
     * @param highLimit los de prioridad Alta cuya espera empezó antes de este instante
     * @param mediumLimit lo mismo para la prioridad Media
     * @param lowLimit lo mismo para la prioridad Baja
     */
    @Query(
            value =
                    "select i from Incident i where "
                            + NEEDS_ATTENTION
                            + """
                            order by
                                case
                                    when i.priority = HIGH then 0
                                    when i.priority = MEDIUM then 1
                                    when i.priority = LOW then 2
                                    else 3
                                end,
                                case when i.status = ASSIGNED then i.assignedAt else i.createdAt end,
                                i.id
                            """,
            countQuery = "select count(i) from Incident i where " + NEEDS_ATTENTION)
    Page<Incident> findNeedingAttention(
            Instant highLimit, Instant mediumLimit, Instant lowLimit, Pageable pageable);

    /**
     * Página de incidentes que cumplen las condiciones (ver {@link IncidentSpecifications}); el
     * orden lo fija el {@code Pageable} (RF-8). Carga el técnico asignado junto al incidente para
     * no consultarlo uno a uno.
     */
    //tiene información de todos los incidentes paginados junto con el tecnico que se asigno a cada incidente 
    @Override
    @EntityGraph(attributePaths = "assignedTo")
    Page<Incident> findAll(Specification<Incident> conditions, Pageable pageable);
}
