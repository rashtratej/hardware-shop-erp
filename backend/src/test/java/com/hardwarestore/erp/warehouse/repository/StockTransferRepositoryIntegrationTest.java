package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.warehouse.entity.StockTransfer;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class StockTransferRepositoryIntegrationTest {

    @Autowired
    private StockTransferRepository transferRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void search_supportsPaginationStatusAndEitherWarehouseFilter() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        Fixture fixture = tx.execute(status -> {
            AppUser user = AppUser.createAdmin(
                    "transfer-repository-" + UUID.randomUUID() + "@example.test",
                    "Transfer Repository Test",
                    "test-password-hash"
            );
            entityManager.persist(user);
            entityManager.flush();

            Warehouse source = Warehouse.create(
                    "SRC-" + UUID.randomUUID().toString().substring(0, 8),
                    "Repository Test Source",
                    null,
                    user.getId()
            );
            Warehouse destination = Warehouse.create(
                    "DST-" + UUID.randomUUID().toString().substring(0, 8),
                    "Repository Test Destination",
                    null,
                    user.getId()
            );

            entityManager.persist(source);
            entityManager.persist(destination);
            entityManager.flush();

            StockTransfer transfer = StockTransfer.create(
                    "ST-" + UUID.randomUUID().toString().substring(0, 12),
                    source,
                    destination,
                    "Repository pagination test",
                    user.getId()
            );
            entityManager.persist(transfer);
            entityManager.flush();

            return new Fixture(
                    source.getId(),
                    destination.getId(),
                    transfer.getId()
            );
        });

        assertNotNull(fixture);

        tx.executeWithoutResult(status -> {
            Page<StockTransfer> all = transferRepository.search(
                    null,
                    null,
                    PageRequest.of(0, 100)
            );

            assertEquals(100, all.getSize());
            assertTrue(all.getTotalElements() >= 1);
            assertTrue(all.getTotalPages() >= 1);
            assertTrue(all.getContent().stream().anyMatch(
                    transfer -> transfer.getId().equals(fixture.transferId())
            ));

            Page<StockTransfer> drafts = transferRepository.search(
                    "DRAFT",
                    fixture.sourceWarehouseId(),
                    PageRequest.of(0, 10)
            );

            assertTrue(drafts.getContent().stream().anyMatch(
                    transfer -> transfer.getId().equals(fixture.transferId())
            ));

            Page<StockTransfer> sourceTransfers = transferRepository.search(
                    null,
                    fixture.sourceWarehouseId(),
                    PageRequest.of(0, 10)
            );

            assertTrue(sourceTransfers.getContent().stream().anyMatch(
                    transfer -> transfer.getId().equals(fixture.transferId())
            ));

            Page<StockTransfer> destinationTransfers = transferRepository.search(
                    null,
                    fixture.destinationWarehouseId(),
                    PageRequest.of(0, 10)
            );

            assertTrue(destinationTransfers.getContent().stream().anyMatch(
                    transfer -> transfer.getId().equals(fixture.transferId())
            ));

            Page<StockTransfer> completed = transferRepository.search(
                    "COMPLETED",
                    null,
                    PageRequest.of(0, 10)
            );

            assertFalse(completed.getContent().stream().anyMatch(
                    transfer -> transfer.getId().equals(fixture.transferId())
            ));
        });
    }

    private record Fixture(
            UUID sourceWarehouseId,
            UUID destinationWarehouseId,
            UUID transferId
    ) {}
}
