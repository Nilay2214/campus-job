package com.placement.demo;

import java.math.BigDecimal;
import java.util.List;

/**
 * Deterministic catalog of authentic Indian fictional student, recruiter, company,
 * institute, city, skill, and job role metadata for demonstration dataset generation.
 *
 * <p>Uses reserved non-deliverable {@code demo.campusjobs.invalid} domains and strictly
 * fictional names/companies.</p>
 */
public final class IndianDemoCatalog {

    private IndianDemoCatalog() {
    }

    public static final String DEFAULT_BATCH_ID = "indian-campus-demo-v1";
    public static final String DEMO_EMAIL_DOMAIN = "demo.campusjobs.invalid";

    public static final int TARGET_STUDENTS = 550;
    public static final int TARGET_RECRUITERS = 75;
    public static final int TARGET_COMPANIES = 75;
    public static final int TARGET_JOBS = 180;
    public static final int TARGET_APPLICATIONS = 1000;

    public static final List<String> FIRST_NAMES = List.of(
            "Aarav", "Vivaan", "Aditya", "Vihaan", "Arjun", "Sai", "Reyansh", "Krishna",
            "Ishaan", "Shaurya", "Atharv", "Pranav", "Kabir", "Rohan", "Siddharth", "Karthik",
            "Rahul", "Nikhil", "Tanmay", "Harsh", "Omkar", "Kunal", "Saurabh", "Yash",
            "Ananya", "Diya", "Sanya", "Aarohi", "Isha", "Kavya", "Meera", "Nisha",
            "Priya", "Riya", "Shruti", "Tanvi", "Vaishnavi", "Aditi", "Bhavna", "Divya",
            "Harshita", "Janvi", "Neha", "Pooja", "Sakshi", "Sneha", "Tejaswini", "Roshni"
    );

    public static final List<String> SURNAMES = List.of(
            "Sharma", "Verma", "Gupta", "Patel", "Joshi", "Kulkarni", "Deshmukh", "Patil",
            "Nair", "Iyer", "Menon", "Reddy", "Naidu", "Choudhary", "Agarwal", "Bansal",
            "Jain", "Mehta", "Shah", "Trivedi", "Deshpande", "Bhosale", "Shinde", "Pawar",
            "Gaikwad", "Singh", "Rajput", "Mukherjee", "Chatterjee", "Bhat", "Hegde", "Kamble",
            "Sawant", "Jadhav", "More", "Kadam", "Rao", "Srinivasan"
    );

    public record CityState(String city, String state) {
        public String formatted() {
            return city + ", " + state;
        }
    }

    public static final List<CityState> CITIES = List.of(
            new CityState("Pune", "Maharashtra"),
            new CityState("Mumbai", "Maharashtra"),
            new CityState("Nashik", "Maharashtra"),
            new CityState("Nagpur", "Maharashtra"),
            new CityState("Bengaluru", "Karnataka"),
            new CityState("Hyderabad", "Telangana"),
            new CityState("Chennai", "Tamil Nadu"),
            new CityState("Delhi", "Delhi"),
            new CityState("Noida", "Uttar Pradesh"),
            new CityState("Gurugram", "Haryana"),
            new CityState("Kolkata", "West Bengal"),
            new CityState("Ahmedabad", "Gujarat"),
            new CityState("Jaipur", "Rajasthan"),
            new CityState("Indore", "Madhya Pradesh"),
            new CityState("Surat", "Gujarat")
    );

    public static final List<String> COLLEGES = List.of(
            "COEP Technological University, Pune",
            "Veermata Jijabai Technological Institute (VJTI), Mumbai",
            "Pune Institute of Computer Technology (PICT), Pune",
            "Visvesvaraya National Institute of Technology (VNIT), Nagpur",
            "National Institute of Technology, Surathkal",
            "R.V. College of Engineering, Bengaluru",
            "PES University, Bengaluru",
            "International Institute of Information Technology (IIIT), Hyderabad",
            "National Institute of Technology, Warangal",
            "Vellore Institute of Technology (VIT), Vellore",
            "Anna University College of Engineering, Chennai",
            "Delhi Technological University (DTU), Delhi",
            "Netaji Subhas University of Technology (NSUT), Delhi",
            "Jadavpur University, Kolkata",
            "Dhirubhai Ambani Institute (DA-IICT), Gandhinagar",
            "Malaviya National Institute of Technology (MNIT), Jaipur",
            "Shri Govindram Seksaria Institute (SGSITS), Indore",
            "Sardar Vallabhbhai National Institute of Technology (SVNIT), Surat",
            "K.K. Wagh Institute of Engineering Education & Research, Nashik",
            "Walchand College of Engineering, Sangli"
    );

    public record AcademicTrack(String degreeDepartment, String branch, String preferredRole, String skills) {
    }

    public static final List<AcademicTrack> ACADEMIC_TRACKS = List.of(
            new AcademicTrack("B.Tech Computer Science", "CSE", "Java Developer",
                    "Java, Spring Boot, MySQL, REST APIs, DSA, Git, Docker"),
            new AcademicTrack("B.Tech Information Technology", "IT", "Full Stack Developer",
                    "Java, Spring Boot, React, JavaScript, MySQL, HTML, CSS, Git"),
            new AcademicTrack("B.E. Computer Engineering", "COMP", "Backend Developer",
                    "Java, Spring Boot, PostgreSQL, REST APIs, Docker, AWS, DSA"),
            new AcademicTrack("B.Tech AI & Data Science", "AIDS", "Data Analyst",
                    "Python, MySQL, PostgreSQL, Data Analytics, Machine Learning, Git"),
            new AcademicTrack("B.Tech Electronics & Telecommunication", "ENTC", "Software Engineer",
                    "Java, Python, DSA, SQL, REST APIs, Git, Linux"),
            new AcademicTrack("B.E. Computer Science", "CSE", "React Developer",
                    "React, JavaScript, HTML, CSS, REST APIs, Git, Tailwind CSS"),
            new AcademicTrack("M.C.A. Computer Applications", "MCA", "QA Engineer",
                    "Java, Python, SQL, REST APIs, Selenium, Git, Manual Testing"),
            new AcademicTrack("B.Tech Computer Science", "CSE", "Python Developer",
                    "Python, Django, PostgreSQL, REST APIs, Docker, Git, DSA"),
            new AcademicTrack("B.Tech Information Technology", "IT", "DevOps Engineer",
                    "AWS, Docker, Linux, Git, CI/CD, Python, MySQL"),
            new AcademicTrack("B.Tech AI & Machine Learning", "AIML", "Machine Learning Engineer",
                    "Python, Machine Learning, Data Analytics, PostgreSQL, Docker, Git")
    );

    public static final List<String> GRADUATION_YEARS = List.of("2024", "2025", "2026", "2027");

    public static final List<String> FEATURED_COMPANIES = List.of(
            "Sahyadri Digital Labs",
            "IndusNova Technologies",
            "Deccan Cloud Systems",
            "BluePine Software",
            "Narmada Analytics",
            "Kaveri Infoworks",
            "WesternByte Solutions",
            "Aravali Tech Labs"
    );

    public static final List<String> COMPANY_PREFIXES = List.of(
            "Godavari", "Vindhya", "Satpura", "Cauvery", "Konkan", "Malwa", "Nilgiri",
            "Shivalik", "Coromandel", "Malabar", "Brahmaputra", "Yamuna", "Sabarmati",
            "Tapi", "Mandovi", "Chambal", "Tungabhadra", "Mahanadi", "Sutlej",
            "Panchavati", "Indrayani", "Triveni", "Navratna", "Dakshin", "Pragati",
            "UjjainSoft", "Vidarbha", "MarathaCore", "NavaSetu", "SuryaPeak",
            "ChandraGrid", "KokanWave", "DeccanPulse", "HaritCloud"
    );

    public static final List<String> COMPANY_SUFFIXES = List.of(
            "Systems", "Digital Labs", "Technologies", "CloudWorks", "Analytics",
            "Software Pvt Ltd", "Infoworks", "Solutions", "Platforms", "AI Labs"
    );

    public static final List<String> INDUSTRIES = List.of(
            "Enterprise SaaS & Cloud",
            "FinTech & Digital Payments",
            "Data Engineering & Analytics",
            "Software Product Engineering",
            "EdTech & Learning Systems",
            "HealthTech & Clinical AI",
            "Logistics & Supply Chain Tech",
            "Cybersecurity & Identity",
            "E-Commerce Infrastructure",
            "Developer Tools & Automation"
    );

    public static final List<String> COMPANY_SIZES = List.of(
            "11-50 employees",
            "51-200 employees",
            "201-500 employees",
            "501-1000 employees",
            "1000+ employees"
    );

    public static final List<String> RECRUITER_DESIGNATIONS = List.of(
            "Campus Hiring Lead",
            "Technical Talent Acquisition Partner",
            "University Relations Manager",
            "Engineering Recruitment Specialist",
            "Senior HR Business Partner"
    );

    public record JobTemplate(
            String title,
            String requiredSkills,
            BigDecimal salaryMin,
            BigDecimal salaryMax,
            String employmentType,
            String workMode,
            String experience,
            String eligibility,
            String description
    ) {
    }

    public static final List<JobTemplate> JOB_TEMPLATES = List.of(
            new JobTemplate("Java Developer", "Java, Spring Boot, MySQL, REST APIs, Git",
                    new BigDecimal("500000"), new BigDecimal("850000"), "FULL_TIME", "HYBRID", "0-2",
                    "B.Tech/B.E./MCA CS/IT 2025/2026 graduates with minimum 6.5 CGPA and strong OOP foundations.",
                    "Design and maintain Spring Boot microservices, write clean REST APIs, optimize relational schemas in MySQL, and collaborate in Agile sprints."),
            new JobTemplate("Backend Developer", "Java, Spring Boot, PostgreSQL, Docker, REST APIs, DSA",
                    new BigDecimal("600000"), new BigDecimal("1100000"), "FULL_TIME", "ONSITE", "0-2",
                    "CS/IT graduates with strong data structures, SQL tuning, and backend concurrency fundamentals.",
                    "Build scalable backend services powering enterprise workflows, implement automated integration tests, and monitor distributed database queries."),
            new JobTemplate("Full Stack Developer", "Java, Spring Boot, React, JavaScript, MySQL, HTML, CSS",
                    new BigDecimal("550000"), new BigDecimal("1000000"), "FULL_TIME", "HYBRID", "0-2",
                    "Open to all final-year engineering students proficient in both frontend SPA and backend API development.",
                    "Deliver end-to-end product features using React, Tailwind/CSS, and Spring Boot REST endpoints with clean authentication and validation."),
            new JobTemplate("React Developer", "React, JavaScript, HTML, CSS, REST APIs, Git",
                    new BigDecimal("450000"), new BigDecimal("800000"), "FULL_TIME", "REMOTE", "Fresher",
                    "B.Tech/MCA graduates passionate about accessible, responsive single-page web interfaces.",
                    "Implement modular React components, state management, responsive dashboards, and client-side form validations integrated with backend APIs."),
            new JobTemplate("Software Engineer", "Java, Python, DSA, MySQL, Git, REST APIs",
                    new BigDecimal("700000"), new BigDecimal("1400000"), "FULL_TIME", "HYBRID", "Fresher",
                    "B.Tech/B.E. CS/IT/ENTC with CGPA >= 7.0 and problem-solving proficiency in DSA.",
                    "Work with core platform engineering squads to design reliable services, participate in peer code reviews, and ship customer-facing modules."),
            new JobTemplate("Graduate Engineer Trainee", "Java, SQL, HTML, CSS, JavaScript, Git",
                    new BigDecimal("380000"), new BigDecimal("550000"), "FULL_TIME", "ONSITE", "Fresher",
                    "2025/2026 engineering freshers across CS, IT, ENTC, and allied branches with zero active backlogs.",
                    "Structured 6-month rotational engineering induction covering backend services, QA automation, cloud basics, and live product delivery."),
            new JobTemplate("QA Engineer", "Java, Python, MySQL, REST APIs, Git",
                    new BigDecimal("400000"), new BigDecimal("700000"), "FULL_TIME", "HYBRID", "0-2",
                    "Graduates with solid analytical skills and interest in API, UI, and regression test automation.",
                    "Author automated test suites for web and REST APIs, track defects across release cycles, and validate release readiness checklists."),
            new JobTemplate("Data Analyst", "Python, MySQL, PostgreSQL, Data Analytics, Git",
                    new BigDecimal("450000"), new BigDecimal("850000"), "FULL_TIME", "HYBRID", "Fresher",
                    "Graduates skilled in SQL querying, Python data wrangling, and KPI dashboard reporting.",
                    "Analyze operational datasets, construct SQL transformations, and partner with stakeholders to surface actionable placement and business insights."),
            new JobTemplate("Python Developer", "Python, PostgreSQL, REST APIs, Docker, Git",
                    new BigDecimal("500000"), new BigDecimal("950000"), "FULL_TIME", "REMOTE", "0-2",
                    "CS/IT/AI graduates experienced in Python API services and relational database modeling.",
                    "Develop clean Python backend services, data pipelines, and asynchronous worker tasks packaged cleanly with Docker."),
            new JobTemplate("DevOps Engineer", "AWS, Docker, Git, Python, Linux",
                    new BigDecimal("600000"), new BigDecimal("1200000"), "FULL_TIME", "HYBRID", "0-2",
                    "Engineering graduates familiar with Linux containers, CI/CD automation, and cloud deployments.",
                    "Maintain Docker container pipelines, automate test/build verification workflows, and improve observability across cloud deployments."),
            new JobTemplate("Business Analyst", "Data Analytics, MySQL, REST APIs, Communication",
                    new BigDecimal("420000"), new BigDecimal("750000"), "FULL_TIME", "ONSITE", "Fresher",
                    "B.Tech/MBA/MCA candidates with strong SQL reporting and requirements documentation clarity.",
                    "Bridge business stakeholders and engineering teams by translating workflows into clear specifications, SQL reports, and acceptance criteria."),
            new JobTemplate("UI/UX Designer", "HTML, CSS, React, JavaScript, Figma",
                    new BigDecimal("400000"), new BigDecimal("720000"), "INTERNSHIP", "REMOTE", "Fresher",
                    "Design-oriented engineering or IT graduates with portfolio samples of modern SaaS interfaces.",
                    "Craft wireframes, accessible color/typography systems, interactive prototypes, and responsive UI specs in collaboration with React engineers."),
            new JobTemplate("Technical Support Engineer", "SQL, Linux, REST APIs, Git, Java",
                    new BigDecimal("360000"), new BigDecimal("580000"), "FULL_TIME", "ONSITE", "Fresher",
                    "Graduates with strong troubleshooting, SQL debugging, and customer communication skills.",
                    "Diagnose customer API and integration tickets, inspect logs safely, reproduce issues for engineering, and maintain knowledge-base runbooks."),
            new JobTemplate("Machine Learning Engineer", "Python, Machine Learning, Data Analytics, Docker, PostgreSQL",
                    new BigDecimal("750000"), new BigDecimal("1600000"), "FULL_TIME", "HYBRID", "0-2",
                    "B.Tech CS/AI/Data Science candidates with coursework or projects in supervised ML and evaluation metrics.",
                    "Build feature extraction pipelines, train and evaluate predictive models, and deploy inference APIs inside containerized services.")
    );
}
