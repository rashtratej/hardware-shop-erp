
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChartOfAccountRepository
        extends JpaRepository<ChartOfAccount, UUID> {

    Optional<ChartOfAccount> findByAccountCode(String accountCode);

    List<ChartOfAccount> findByActiveTrueOrderByAccountCodeAsc();

    List<ChartOfAccount> findByAccountTypeOrderByAccountCodeAsc(
            ChartOfAccount.AccountType accountType
    );

    List<ChartOfAccount> findAllByOrderByAccountCodeAsc();

    boolean existsByAccountCode(String accountCode);
}
