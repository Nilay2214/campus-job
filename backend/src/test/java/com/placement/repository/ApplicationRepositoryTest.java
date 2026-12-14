package com.placement.repository;

import com.placement.entity.Application;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
class ApplicationRepositoryTest {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Test
    void demoBatchQueriesOnlyReturnAndDeleteTheRequestedBatch() {
        applicationRepository.saveAll(List.of(
                demoApplication("batch-a"),
                demoApplication("batch-b"),
                Application.builder().demoBatchId("batch-a").build()));
        applicationRepository.flush();

        assertEquals(1, applicationRepository.findByDemoDataTrueAndDemoBatchId("batch-a").size());
        assertEquals(1, applicationRepository.deleteDemoBatch("batch-a"));
        assertEquals(0, applicationRepository.findByDemoDataTrueAndDemoBatchId("batch-a").size());
        assertEquals(1, applicationRepository.findByDemoDataTrueAndDemoBatchId("batch-b").size());
        assertEquals(1, applicationRepository.countByDemoDataTrue());
    }

    private Application demoApplication(String batchId) {
        return Application.builder().demoData(true).demoBatchId(batchId).build();
    }
}
