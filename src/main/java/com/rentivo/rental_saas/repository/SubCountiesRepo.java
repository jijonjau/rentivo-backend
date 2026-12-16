package com.rentivo.rental_saas.repository;

import com.rentivo.rental_saas.entity.SubCounties;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SubCountiesRepo extends JpaRepository<SubCounties, Long> {

    List<SubCounties> findByCounty_IdOrderByNameAsc(Long countyId);

    boolean existsByNameAndCounty_Id(String name, Long countyId);
}
