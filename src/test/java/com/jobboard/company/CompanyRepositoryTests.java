package com.jobboard.company;

import com.jobboard.TestcontainersConfiguration;
import com.jobboard.auth.Account;
import com.jobboard.auth.AccountRepository;
import com.jobboard.auth.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
class CompanyRepositoryTests {

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void companyProfileUsesTheAccountsId() {
        Account account = accounts.save(new Account("hr@acme.eu", "hash", Role.COMPANY));
        companies.save(new Company(account, "Acme"));
        flushAndClear();

        Company found = companies.findById(account.getId()).orElseThrow();

        assertThat(found.getAccountId()).isEqualTo(account.getId());
        assertThat(found.getName()).isEqualTo("Acme");
    }

    @Test
    void anAccountWithACompanyCannotBeDeleted() {
        Account account = accounts.save(new Account("hr@acme.eu", "hash", Role.COMPANY));
        companies.save(new Company(account, "Acme"));
        flushAndClear();

        // No ON DELETE CASCADE for companies: they are only soft-deleted (M7), so MySQL refuses.
        assertThatThrownBy(() -> {
            accounts.deleteById(account.getId());
            accounts.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
