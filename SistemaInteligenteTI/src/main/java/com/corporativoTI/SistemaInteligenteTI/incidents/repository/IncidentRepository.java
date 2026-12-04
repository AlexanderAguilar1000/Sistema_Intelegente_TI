package com.corporativoTI.SistemaInteligenteTI.incidents.repository;

import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface IncidentRepository
        extends JpaRepository<Incident, Long>, JpaSpecificationExecutor<Incident> {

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
