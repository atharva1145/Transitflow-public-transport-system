package com.transitflow.repository;

import com.transitflow.domain.TransitRoute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransitRouteRepository extends JpaRepository<TransitRoute, Long> {
    Optional<TransitRoute> findByRouteCode(String routeCode);
    List<TransitRoute> findByActiveTrueOrderByRouteCodeAsc();
}
