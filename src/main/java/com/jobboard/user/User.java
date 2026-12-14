package com.jobboard.user;

import com.jobboard.auth.Account;
import com.jobboard.file.StoredFile;
import com.jobboard.reference.Skill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A job seeker's profile. Maps to {@code users}; one per USER account.
 */
@Entity
@Table(name = "users")
public class User {

    /** Same value as the account's id: @MapsId copies it from {@link #account} when saving. */
    @Id
    private Long accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    /** Stored as text ("3f2c...-..."), which is easy to read in the database. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, updatable = false)
    private UUID publicId;

    private String firstName;

    private String lastName;

    private String headline;

    @Column(columnDefinition = "TEXT")
    private String bio;

    private String phone;

    private String city;

    /** ISO code of an EU country, e.g. "DE". */
    private String country;

    private boolean profilePublic;

    /**
     * Many-to-many through the join table user_skills. A Set, not a List: a skill is either there or
     * not, and Hibernate handles Sets more efficiently for many-to-many. LAZY is the default here.
     */
    /**
     * @BatchSize: when a list of users shows their skills, Hibernate loads the skills of up to 50 users
     * with one query (WHERE user_id IN (...)) instead of one query per user. For a collection this is the
     * way to avoid N+1 with paging; a JOIN would multiply the rows and break LIMIT.
     */
    @BatchSize(size = 50)
    @ManyToMany
    @JoinTable(name = "user_skills",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "skill_id"))
    private Set<Skill> skills = new HashSet<>();

    /**
     * The current CV. Many-to-one rather than one-to-one: from M6 on, applications point to the same file,
     * so one file can be referenced from several places.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cv_file_id")
    private StoredFile cv;

    protected User() {
    }

    public User(Account account, String firstName, String lastName) {
        this.account = account;
        this.publicId = UUID.randomUUID();
        this.firstName = firstName;
        this.lastName = lastName;
    }

    /** Replaces every editable field: PUT sends the whole profile. */
    public void updateProfile(String firstName, String lastName, String headline, String bio, String phone,
                              String city, String country, boolean profilePublic) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.headline = headline;
        this.bio = bio;
        this.phone = phone;
        this.city = city;
        this.country = country;
        this.profilePublic = profilePublic;
    }

    /** Hibernate compares the old and new set and writes the INSERTs/DELETEs in user_skills. */
    public void replaceSkills(Collection<Skill> newSkills) {
        skills.clear();
        skills.addAll(newSkills);
    }

    /** Sets the new CV (or null to remove it) and returns the one it replaces, or null. */
    public StoredFile replaceCv(StoredFile newCv) {
        StoredFile old = cv;
        cv = newCv;
        return old;
    }

    public StoredFile getCv() {
        return cv;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public UUID getPublicId() {
        return publicId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getHeadline() {
        return headline;
    }

    public String getBio() {
        return bio;
    }

    public String getPhone() {
        return phone;
    }

    public String getCity() {
        return city;
    }

    public String getCountry() {
        return country;
    }

    public boolean isProfilePublic() {
        return profilePublic;
    }

    /** Read-only view: changes go through replaceSkills(). */
    public Set<Skill> getSkills() {
        return Collections.unmodifiableSet(skills);
    }
}
