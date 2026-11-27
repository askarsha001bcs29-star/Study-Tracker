# 📚 Study Tracker – A Smart Study Companion

**Study Tracker** is a Java-based desktop application designed to help students organize their study schedules, monitor academic progress, improve learning habits and stay motivated.

The application combines study session management, a focus timer, AI-powered learning assistance, practice tests and achievement badges in one place.

## ✨ Key Features

### 1. User Registration and Login
- Create a new student account.
- Secure login and logout functionality.
- Password protection using salted PBKDF2 hashing.
- Individual student data management.

### 2. Dashboard
- Displays total study hours and completed sessions.
- Shows subject-wise study statistics.
- Visualizes study progress using charts.
- Displays daily study goals and motivational quotes.

### 3. Study Session Management
- Add study sessions with date, subject, topic, duration and mood.
- Search and sort study records.
- Delete selected sessions.
- Store individual study records in MySQL.

### 4. Focus Study Timer
- Start, pause and reset the timer.
- Set a focused study duration.
- Automatically record completed study sessions.
- Track time spent on different subjects.

### 5. Learn and Practice
- Generate AI-powered study notes.
- Select subjects, topics and difficulty levels.
- Take topic-based practice tests.
- View scores, correct answers and explanations.
- Use an offline question bank when AI is unavailable.

### 6. AI Tutor
- Ask questions from different subjects.
- Get explanations of difficult concepts.
- Generate summaries and key points.
- Receive learning assistance through an AI-powered chat interface.
- Supports Google Gemini and offline Ollama integration.

### 7. Achievements and Progress
- Earn achievement badges based on performance.
- Track study streaks and learning progress.
- View subject-wise test results.
- Identify topics that need more attention.
- Receive recommendations for further learning.

## 🛠️ Technologies Used

| Technology | Purpose |
|---|---|
| Java | Core programming language |
| Java Swing | Graphical User Interface |
| Java AWT | UI components and graphics |
| MySQL | Database management |
| JDBC | Java–MySQL connectivity |
| Google Gemini API | AI-powered learning assistance |
| Ollama | Offline AI assistance |

## 🏗️ System Architecture

The application follows a layered desktop application architecture.

1. **Presentation Layer:** Java Swing interface.
2. **Application Layer:** Study session, learning, authentication and progress logic.
3. **Database Layer:** MySQL database accessed using JDBC.
4. **AI Integration:** Gemini API and offline Ollama support.

## 🗄️ Database Design

The application uses a MySQL database named `study_tracker`.

The database contains five main tables:

| Table | Purpose |
|---|---|
| `users` | Student account and authentication details |
| `study_goals` | Daily study goals |
| `study_sessions` | Study session records |
| `learning_attempts` | Practice test results |
| `earned_badges` | Student achievement records |

The application initializes the database tables when it starts, if they do not already exist.

## ⚙️ Requirements

### Software Requirements
- Java Development Kit (JDK 11 or later)
- MySQL Server 8.0
- MySQL Connector/J JDBC driver
- IDE such as Visual Studio Code, IntelliJ IDEA or NetBeans
- Internet connection for online AI features
- Google Gemini API key for Gemini integration, or a locally running Ollama installation

### Hardware Requirements
- Windows, Linux or macOS
- Minimum 4 GB RAM (8 GB recommended)
- Dual-core processor or higher
- Approximately 500 MB free disk space

## 🚀 Installation and Setup

### Step 1: Clone the Repository

```bash
git clone https://github.com/askarsha001bcs29-star/Study-Tracker.git
```

### Step 2: Open the Project

Open the downloaded project folder in your preferred Java IDE.

### Step 3: Configure MySQL

1. Install and start MySQL Server.
2. Configure the MySQL username using the `MYSQL_USER` environment variable.
3. Configure the database password using `STUDYTRACKER_DB_PASSWORD`.
4. The application uses the database `study_tracker`.
5. Ensure the MySQL Connector/J driver is available in the project classpath.

The application creates its database and required tables during initialization.

### Step 4: Configure AI Features

Configure your Gemini API key securely for online AI functionality, or configure Ollama for offline AI assistance.

Never upload API keys or database passwords to GitHub.

### Step 5: Run the Application

Compile the Java source files with the required JDBC driver available in the classpath, then run the application's login entry point.

Follow the project source code and IDE configuration for the exact launch class.

## 🔐 Security

- Passwords are stored using salted PBKDF2 hashing.
- Database operations use prepared statements.
- Database credentials are configured separately from source code.
- Student records are associated with individual user accounts.

## 🎯 Project Objectives

- Improve students' study planning and time management.
- Encourage consistent study habits through daily goals and achievements.
- Provide a centralized platform for tracking academic progress.
- Support self-learning through AI-based explanations and practice tests.
- Help students identify their strengths and areas for improvement.

## 🔮 Future Enhancements

- Daily and weekly study reports.
- More offline question banks.
- Mobile companion application.
- Browser extension for improved study productivity.
- Additional learning analytics and recommendations.

## 👩‍💻 Project Information

**Project Name:** Study Tracker – A Smart Study Companion

**Domain:** Java Desktop Application / Educational Technology

**Department:** Computer Science and Engineering

**Developed By:**
- ASKARSHA A (25BCS105)
**Institution:** Mepco Schlenk Engineering College (Autonomous), Sivakasi

## ❤️ Acknowledgement

Developed as an academic mini project with the aim of making student learning more organized, productive and engaging.

---

⭐ If you find this project useful, consider giving the repository a star!

**Repository:** https://github.com/askarsha001bcs29-star/Study-Tracker
