package com.rentivo.rental_saas.repository;

import com.rentivo.rental_saas.entity.Counties;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CountiesRepo extends JpaRepository<Counties, Long> {

    Optional<Counties> findByCountyCode(String countyCode);

    List<Counties> findAllByOrderByNameAsc();
}
