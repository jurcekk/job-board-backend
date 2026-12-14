package com.jobboard.dev;

import com.jobboard.auth.Account;
import com.jobboard.auth.AccountRepository;
import com.jobboard.auth.Role;
import com.jobboard.company.Company;
import com.jobboard.company.CompanyRepository;
import com.jobboard.company.CompanySize;
import com.jobboard.job.EmploymentType;
import com.jobboard.job.ExperienceLevel;
import com.jobboard.job.JobPosting;
import com.jobboard.job.JobPosting.JobDetails;
import com.jobboard.job.JobPostingRepository;
import com.jobboard.job.Salary;
import com.jobboard.job.SalaryPeriod;
import com.jobboard.job.WorkMode;
import com.jobboard.reference.Category;
import com.jobboard.reference.CategoryRepository;
import com.jobboard.reference.Industry;
import com.jobboard.reference.IndustryRepository;
import com.jobboard.reference.Skill;
import com.jobboard.reference.SkillService;
import com.jobboard.user.User;
import com.jobboard.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Sample data for local development: 10 companies across the EU, 200 jobs in every state, and 2 job
 * seekers, so the search has something to find. Every account's password is {@value #PASSWORD}.
 * <p>
 * Runs once on startup, only with the "dev" profile and app.dev-data.enabled=true (never in tests or
 * production). The random choices use a fixed seed (42), so every fresh database gets the same data.
 * Jobs are dated relative to the day of seeding; after 60 days they've all expired. To start over, wipe
 * the database: {@code docker compose down -v}.
 */
@Component
@Profile("dev")
@ConditionalOnBooleanProperty("app.dev-data.enabled")
class DevDataSeeder implements ApplicationRunner {

    static final String PASSWORD = "dev-password";
    static final int JOB_COUNT = 200;

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private record SeedCompany(String name, String email, String industry, CompanySize size, String city,
                               String country, double salaryLevel, String about) {
    }

    private record JobTemplate(String title, String category, ExperienceLevel level, int monthlyMin,
                               int monthlyMax, List<String> skills) {
    }

    /** salaryLevel: rough pay level of the country, Germany = 1.0. */
    private static final List<SeedCompany> COMPANIES = List.of(
            new SeedCompany("Northwind Software", "hr@northwind.example", "Information Technology",
                    CompanySize.S_51_200, "Berlin", "DE", 1.0, "We build booking software for hotels."),
            new SeedCompany("Canal Data", "jobs@canaldata.example", "Information Technology",
                    CompanySize.S_11_50, "Amsterdam", "NL", 1.0, "Analytics for e-commerce shops."),
            new SeedCompany("Lumière Finance", "careers@lumiere.example", "Financial Services",
                    CompanySize.S_501_1000, "Paris", "FR", 0.95, "A digital bank for small businesses."),
            new SeedCompany("Alpska Logistika", "zaposlitev@alpska.example", "Transport & Logistics",
                    CompanySize.S_201_500, "Ljubljana", "SI", 0.6, "Road and rail freight across the Alps."),
            new SeedCompany("Sol Health", "talento@solhealth.example", "Healthcare & Pharmaceuticals",
                    CompanySize.S_1000_PLUS, "Madrid", "ES", 0.75, "Clinics and telemedicine."),
            new SeedCompany("Wisła Games", "praca@wislagames.example", "Media & Entertainment",
                    CompanySize.S_51_200, "Warsaw", "PL", 0.55, "Indie studio making strategy games."),
            new SeedCompany("Liffey Cloud", "jobs@liffeycloud.example", "Telecommunications",
                    CompanySize.S_201_500, "Dublin", "IE", 1.05, "Cloud hosting for European companies."),
            new SeedCompany("Donau Motors", "karriere@donaumotors.example", "Automotive",
                    CompanySize.S_1000_PLUS, "Vienna", "AT", 0.95, "Electric drivetrains for buses."),
            new SeedCompany("Brera Design Studio", "lavoro@brera.example", "Consulting & Professional Services",
                    CompanySize.S_11_50, "Milan", "IT", 0.8, "Product design for startups."),
            new SeedCompany("Tejo Energy", "carreiras@tejo.example", "Energy & Utilities",
                    CompanySize.S_501_1000, "Lisbon", "PT", 0.6, "Solar and wind farms."));

    /** Monthly gross salary range in Germany; other countries are scaled by their salaryLevel. */
    private static final List<JobTemplate> TEMPLATES = List.of(
            new JobTemplate("Java Backend Developer", "Software Development", ExperienceLevel.MID, 4000, 5500,
                    List.of("Java", "Spring Boot", "SQL", "Docker")),
            new JobTemplate("Senior Java Engineer", "Software Development", ExperienceLevel.SENIOR, 6000, 8000,
                    List.of("Java", "Kotlin", "Kubernetes", "AWS")),
            new JobTemplate("Frontend Developer", "Software Development", ExperienceLevel.MID, 3800, 5200,
                    List.of("TypeScript", "React", "CSS")),
            new JobTemplate("Junior Python Developer", "Software Development", ExperienceLevel.JUNIOR, 2800, 3600,
                    List.of("Python", "Django", "SQL")),
            new JobTemplate("Engineering Team Lead", "Software Development", ExperienceLevel.LEAD, 7500, 9500,
                    List.of("Java", "Leadership", "Architecture")),
            new JobTemplate("DevOps Engineer", "IT Operations & Support", ExperienceLevel.SENIOR, 5500, 7500,
                    List.of("Docker", "Kubernetes", "Terraform", "Linux")),
            new JobTemplate("IT Support Specialist", "IT Operations & Support", ExperienceLevel.ENTRY, 2200, 2800,
                    List.of("Windows", "Networking")),
            new JobTemplate("Data Analyst", "Data & Analytics", ExperienceLevel.MID, 3500, 4800,
                    List.of("SQL", "Python", "Power BI")),
            new JobTemplate("Data Engineer", "Data & Analytics", ExperienceLevel.SENIOR, 5500, 7200,
                    List.of("Python", "Spark", "SQL", "Airflow")),
            new JobTemplate("UX/UI Designer", "Design & UX", ExperienceLevel.MID, 3500, 4800,
                    List.of("Figma", "User Research")),
            new JobTemplate("Product Manager", "Product Management", ExperienceLevel.SENIOR, 5500, 7500,
                    List.of("Roadmapping", "Agile", "Jira")),
            new JobTemplate("Marketing Specialist", "Marketing & Communications", ExperienceLevel.JUNIOR, 2800,
                    3500, List.of("SEO", "Content Marketing", "Google Analytics")),
            new JobTemplate("Account Executive", "Sales & Business Development", ExperienceLevel.MID, 3500, 5000,
                    List.of("B2B Sales", "CRM", "Negotiation")),
            new JobTemplate("Customer Support Agent", "Customer Service", ExperienceLevel.ENTRY, 2000, 2600,
                    List.of("Zendesk", "Communication")),
            new JobTemplate("Accountant", "Finance & Accounting", ExperienceLevel.MID, 3200, 4300,
                    List.of("IFRS", "Excel", "SAP")),
            new JobTemplate("HR Generalist", "Human Resources", ExperienceLevel.MID, 3000, 4000,
                    List.of("Recruiting", "Labour Law")),
            new JobTemplate("Logistics Coordinator", "Logistics & Supply Chain", ExperienceLevel.JUNIOR, 2600, 3300,
                    List.of("SAP", "Excel", "Planning")));

    private final AccountRepository accounts;
    private final CompanyRepository companies;
    private final UserRepository users;
    private final JobPostingRepository jobs;
    private final CategoryRepository categories;
    private final IndustryRepository industries;
    private final SkillService skillService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    DevDataSeeder(AccountRepository accounts, CompanyRepository companies, UserRepository users,
                  JobPostingRepository jobs, CategoryRepository categories, IndustryRepository industries,
                  SkillService skillService, PasswordEncoder passwordEncoder, Clock clock) {
        this.accounts = accounts;
        this.companies = companies;
        this.users = users;
        this.jobs = jobs;
        this.categories = categories;
        this.industries = industries;
        this.skillService = skillService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    /** All or nothing: if anything fails, the transaction leaves the database as it was. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accounts.existsByEmail(COMPANIES.getFirst().email())) {
            log.info("Dev data is already there; nothing to add.");
            return;
        }
        Random random = new Random(42);
        // Hashing is slow on purpose (that's what protects passwords), so hash once and reuse it.
        String passwordHash = passwordEncoder.encode(PASSWORD);
        Map<String, Category> categoryByName = byName(categories.findAll(), Category::getName);
        Map<String, Industry> industryByName = byName(industries.findAll(), Industry::getName);
        Map<String, Skill> skillByName = byName(skillService.findOrCreate(
                TEMPLATES.stream().flatMap(template -> template.skills().stream()).distinct().toList()),
                Skill::getName);

        List<Company> seededCompanies = COMPANIES.stream()
                .map(seed -> createCompany(seed, passwordHash, industryByName))
                .toList();
        for (int i = 0; i < JOB_COUNT; i++) {
            int companyIndex = random.nextInt(seededCompanies.size());
            createJob(random, seededCompanies.get(companyIndex), COMPANIES.get(companyIndex), categoryByName,
                    skillByName);
        }
        createUser("anna@jobseeker.example", "Anna", "Novak", "Backend developer", "Ljubljana", "SI", true,
                passwordHash, List.of(skillByName.get("Java"), skillByName.get("Spring Boot"), skillByName.get("SQL")));
        createUser("marko@jobseeker.example", "Marko", "Horvat", "Data analyst", "Zagreb", "HR", false,
                passwordHash, List.of(skillByName.get("Python"), skillByName.get("SQL")));

        log.info("Dev data added: {} companies, {} jobs, 2 job seekers. Log in as {} (company) or "
                        + "anna@jobseeker.example (user), password \"{}\".",
                COMPANIES.size(), JOB_COUNT, COMPANIES.getFirst().email(), PASSWORD);
    }

    private Company createCompany(SeedCompany seed, String passwordHash, Map<String, Industry> industryByName) {
        Account account = verifiedAccount(seed.email(), passwordHash, Role.COMPANY);
        Company company = new Company(account, seed.name());
        company.updateProfile(seed.name(), seed.about() + " Based in " + seed.city() + ".",
                "https://" + seed.email().substring(seed.email().indexOf('@') + 1),
                industryByName.get(seed.industry()), seed.size(), seed.city(), seed.country());
        return companies.save(company);
    }

    /**
     * One job with random but believable values. About 85% are public; the rest are drafts, closed,
     * deleted or expired, so the search has something to leave out.
     */
    private void createJob(Random random, Company company, SeedCompany seed, Map<String, Category> categoryByName,
                           Map<String, Skill> skillByName) {
        JobTemplate template = TEMPLATES.get(random.nextInt(TEMPLATES.size()));
        WorkMode workMode = pick(random, WorkMode.HYBRID, WorkMode.HYBRID, WorkMode.ON_SITE, WorkMode.REMOTE);
        EmploymentType type = pick(random, EmploymentType.FULL_TIME, EmploymentType.FULL_TIME,
                EmploymentType.FULL_TIME, EmploymentType.FULL_TIME, EmploymentType.PART_TIME, EmploymentType.CONTRACT);
        LocalDate today = LocalDate.now(clock);
        Instant now = clock.instant();
        Instant createdAt = now.minus(Duration.ofMinutes(random.nextInt(60 * 24 * 45))); // within the last 45 days

        JobDetails details = new JobDetails(
                template.title(),
                description(template, seed),
                workMode,
                type,
                template.level(),
                categoryByName.get(template.category()),
                template.skills().stream().map(skillByName::get).toList(),
                salary(random, template, seed, type),
                workMode == WorkMode.REMOTE ? null : seed.city(),
                seed.country(),
                today.plusDays(1 + random.nextInt(60)));
        JobPosting job = new JobPosting(company, details, createdAt);

        int fate = random.nextInt(100);
        if (fate >= 7) { // 7% stay drafts
            Instant anHourLater = createdAt.plus(Duration.ofHours(1));
            job.publish(anHourLater.isAfter(now) ? now : anHourLater);
        }
        if (fate >= 7 && fate < 11) {
            job.close(now);
        } else if (fate >= 11 && fate < 14) {
            job.delete(now);
        }
        JobPosting saved = jobs.save(job);
        if (fate >= 14 && fate < 17) {
            // Expired: the API never accepts a past date, so it's set on the saved row directly, as if
            // time had passed. (Bypassing the rules is fine for sample data, never for real code.)
            saved.update(new JobDetails(details.title(), details.description(), details.workMode(),
                    details.employmentType(), details.experienceLevel(), details.category(), details.skills(),
                    details.salary(), details.city(), details.country(), today.minusDays(1 + random.nextInt(10))),
                    now);
        }
    }

    /** Contracts are paid per hour, a few jobs per year, most per month. Rounded like real ads. */
    private static Salary salary(Random random, JobTemplate template, SeedCompany seed, EmploymentType type) {
        double min = template.monthlyMin() * seed.salaryLevel();
        double max = template.monthlyMax() * seed.salaryLevel();
        if (type == EmploymentType.PART_TIME) {
            min /= 2;
            max /= 2;
        }
        if (type == EmploymentType.CONTRACT) {
            return salary(min / 160 * 1.3, max / 160 * 1.3, 1, SalaryPeriod.HOUR); // contractors earn more per hour
        }
        if (random.nextInt(5) == 0) {
            return salary(min * 12, max * 12, 1000, SalaryPeriod.YEAR);
        }
        return salary(min, max, 100, SalaryPeriod.MONTH);
    }

    private static Salary salary(double min, double max, int roundTo, SalaryPeriod period) {
        return new Salary(round(min, roundTo), round(max, roundTo), Salary.EUR, period);
    }

    private static BigDecimal round(double amount, int roundTo) {
        return BigDecimal.valueOf(Math.round(amount / roundTo) * (long) roundTo).setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String description(JobTemplate template, SeedCompany seed) {
        String skills = template.skills().stream().map(skill -> "- " + skill).collect(Collectors.joining("\n"));
        return """
                ## About %s
                %s

                ## The role
                As our new %s you'll work in a small, friendly team on things that matter to our customers.

                ## What you bring
                %s

                ## What we offer
                - Flexible working hours
                - 25 days of paid holiday
                - A yearly learning budget
                """.formatted(seed.name(), seed.about(), template.title(), skills);
    }

    private void createUser(String email, String firstName, String lastName, String headline, String city,
                            String country, boolean profilePublic, String passwordHash, List<Skill> skills) {
        Account account = verifiedAccount(email, passwordHash, Role.USER);
        User user = new User(account, firstName, lastName);
        user.updateProfile(firstName, lastName, headline, "Looking for my next challenge.", null, city, country,
                profilePublic);
        user.replaceSkills(Set.copyOf(skills));
        users.save(user);
    }

    private Account verifiedAccount(String email, String passwordHash, Role role) {
        Account account = new Account(email, passwordHash, role);
        account.markEmailVerified();
        return accounts.save(account);
    }

    @SafeVarargs
    private static <T> T pick(Random random, T... options) {
        return options[random.nextInt(options.length)];
    }

    private static <T> Map<String, T> byName(Iterable<T> items, Function<T, String> name) {
        return StreamSupport.stream(items.spliterator(), false)
                .collect(Collectors.toMap(name, Function.identity()));
    }
}
