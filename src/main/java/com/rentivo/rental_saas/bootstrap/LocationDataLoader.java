package com.rentivo.rental_saas.bootstrap;

import com.rentivo.rental_saas.entity.Counties;
import com.rentivo.rental_saas.entity.SubCounties;
import com.rentivo.rental_saas.repository.CountiesRepo;
import com.rentivo.rental_saas.repository.SubCountiesRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(
        prefix = "app.data-import",
        name = "enabled",
        havingValue = "true"
)
public class LocationDataLoader implements CommandLineRunner {

    private final CountiesRepo countiesRepo;
    private final SubCountiesRepo subCountiesRepo;
    private final ObjectMapper objectMapper;

    @Value("${app.data-import.counties-file}" )
    private String countiesFile;

    @Value("${app.data-import.sub-counties-file}" )
    private String subCountiesFile;

    @Override
    @Transactional
    public void run(String @NonNull ... args) throws Exception {
        importCounties();
        importSubCounties();

        log.info("Kenya location data import completed successfully." );
    }

    private void importCounties() throws IOException {

        JsonNode records = objectMapper.readTree(
                new ClassPathResource(countiesFile).getInputStream()
        );

        for (JsonNode record : records) {

            String code = record.path("id" ).stringValue();
            String name = record.path("name" ).path("en" ).stringValue();

            if (code.isBlank() || name.isBlank()) {
                continue;
            }

            if (countiesRepo.findByCountyCode(code).isEmpty()) {

                Counties county = Counties.builder()
                        .countyCode(code)
                        .name(name)
                        .build();

                countiesRepo.save(county);
            }
        }
    }

    private void importSubCounties() throws IOException {

        JsonNode records = objectMapper.readTree(
                new ClassPathResource(subCountiesFile).getInputStream()
        );

        for (JsonNode record : records) {

            String name = record.path("name" ).path("en" ).stringValue();
            String countyCode = record.path("parent" ).path("id" ).stringValue();

            if (name.isBlank() || countyCode.isBlank()) {
                continue;
            }

            Counties county = countiesRepo.findByCountyCode(countyCode)
                    .orElseThrow(() -> new IllegalStateException(
                            "County not found for sub-county: " + name
                    ));

            if (!subCountiesRepo.existsByNameAndCounty_Id(
                    name, county.getId())) {

                SubCounties subCounty = SubCounties.builder()
                        .name(name)
                        .county(county)
                        .build();

                subCountiesRepo.save(subCounty);
            }
        }
    }
}