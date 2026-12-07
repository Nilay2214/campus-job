package com.placement.demo;

import com.placement.dto.DemoDataSeedSummary;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Isolated CLI runner active ONLY when the {@code demo-seed} Spring profile is explicitly enabled.
 * Never executes on ordinary {@code dev}, {@code prod}, or {@code default} startup.
 *
 * <p>Supported arguments: {@code --demo.action=dry-run|seed|rollback} (default {@code dry-run}),
 * {@code --demo.batch-id=indian-campus-demo-v1}.</p>
 */
@Component
@Profile("demo-seed")
@RequiredArgsConstructor
@Slf4j
public class DemoSeedCommandRunner implements ApplicationRunner {

    private final DemoDataSeedService demoDataSeedService;

    @Override
    public void run(ApplicationArguments args) {
        String action = args.containsOption("demo.action") && !args.getOptionValues("demo.action").isEmpty()
                ? args.getOptionValues("demo.action").get(0)
                : "dry-run";
        String batchId = args.containsOption("demo.batch-id") && !args.getOptionValues("demo.batch-id").isEmpty()
                ? args.getOptionValues("demo.batch-id").get(0)
                : IndianDemoCatalog.DEFAULT_BATCH_ID;

        DemoDataSeedSummary summary;
        if ("seed".equalsIgnoreCase(action)) {
            summary = demoDataSeedService.executeSeed(batchId);
        } else if ("rollback".equalsIgnoreCase(action)) {
            summary = demoDataSeedService.rollbackBatch(batchId);
        } else {
            summary = demoDataSeedService.dryRun(batchId);
        }
        log.info("DemoSeedCommandRunner [action={}, batchId={}]: {}", action, summary.getBatchId(), summary);
    }
}
