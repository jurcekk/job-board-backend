package com.jobboard.user;

import com.jobboard.TestcontainersConfiguration;
import com.jobboard.auth.Account;
import com.jobboard.auth.AccountRepository;
import com.jobboard.auth.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
class UserRepositoryTests {

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private UserRepository users;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void userProfileUsesTheAccountsId() {
        Account account = accounts.save(new Account("anna@example.com", "hash", Role.USER));
        users.save(new User(account, "Anna", "Novak"));
        flushAndClear();

        User found = users.findById(account.getId()).orElseThrow();

        assertThat(found.getAccountId()).isEqualTo(account.getId());
        assertThat(found.getFirstName()).isEqualTo("Anna");
        assertThat(found.getLastName()).isEqualTo("Novak");
    }

    @Test
    void deletingTheAccountAlsoDeletesTheUser() {
        Account account = accounts.save(new Account("anna@example.com", "hash", Role.USER));
        users.save(new User(account, "Anna", "Novak"));
        flushAndClear();

        accounts.deleteById(account.getId());
        flushAndClear();

        // ON DELETE CASCADE in the migration removed the users row together with the account.
        assertThat(users.findById(account.getId())).isEmpty();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
