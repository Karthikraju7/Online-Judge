# Online Coding Judge Platform
 
A **full-stack online coding judge** platform supporting **Python, Java, and C++**, designed for secure, scalable, and efficient code evaluation.  
Built with **Spring Boot, MySQL, Kafka, Redis, React, Docker, and JWT authentication**.
 
**Main aim:** This platform simulates a pure interview environment. You won’t see topic names or any hints, and failed test cases are hidden. You have to think through the problem carefully and dry-run your code, just like in a real coding interview.
 
---
 
## Features
 
- **Multi-language Support** – Execute and evaluate submissions in **Python, Java, and C++**.
- **Secure Authentication** – Login & registration flow with:  
  - Email verification  
  - Forgot password email flow  
  - JWT-based authentication  
  - Role-based access (admin APIs and hidden test cases are admin only)
- **Code Evaluation Engine** – Modular execution system with:  
  - Structured test cases, all run in a single container call  
  - Secure verdicts (Accepted, Wrong Answer, TLE, MLE, Compilation Error)
- **Asynchronous Submissions** – Submit returns a submission id right away (status `QUEUED`). The frontend checks the status until the verdict is ready.
- **Kafka Workers** – Submissions are sent to Kafka and judged by independent workers:  
  - Consumer group with 3 partitions  
  - Retries and a dead-letter topic for failed messages  
  - Recovery job that picks up stuck submissions
- **Redis Caching** – Problems and hidden test cases are cached for 10 minutes and cleared when an admin edits a problem. If Redis is down, the app falls back to MySQL.
- **Admin Panel** – Manage problems with:  
  - Add/Edit problem functionality  
  - Hidden test case handling  
  - Custom evaluation logic for each language
- **AI Coding Assistant** – Analyze your code without giving full solutions:  
  - Suggest improvements and optimizations  
  - Explain mistakes and guide error correction  
  - Analyze **time and space complexity**  
  - Focus on **thought process**, not direct code
- **Scalable Architecture** – Docker-based isolated execution with warm containers per language. Add more workers by starting more instances.
- **Submission Tracking** – Store and track all submissions with detailed verdicts, time and memory
---
 
## Architecture
 
```mermaid
flowchart LR
    C["React Client"] -->|"1. POST /submit"| A["Spring Boot API"]
    A -->|"2. save as QUEUED"| DB[("MySQL")]
    A -->|"3. send submission id"| K["Kafka: submissions (3 partitions)"]
    A -->|"4. return submission id"| C
    C -->|"5. poll status"| A
    K --> W1["Worker 1"]
    K --> W2["Worker 2"]
    K --> W3["Worker 3"]
    W1 --> X["Warm Docker containers"]
    W2 --> X
    W3 --> X
    W1 --> DB
    W2 --> DB
    W3 --> DB
    W1 <--> R[("Redis cache")]
    A <--> R
    K -.->|"failed after retries"| DLT["submissions.DLT"]
```
 
**How a submission flows**
 
1. The user submits code. The API saves it as `QUEUED` in MySQL and sends the submission id to Kafka.
2. The API returns the id immediately, and the frontend polls `GET /problems/submissions/{id}`.
3. A worker takes the message and marks the submission `RUNNING`. Only one worker can claim it. It runs all test cases in a warm Docker container and saves the verdict.
4. If a message keeps failing, it goes to the dead-letter topic and the submission is marked `FAILED`. A recovery job re-queues submissions that get stuck.
---
 
## Performance
 
Tested on a laptop with 6 CPU cores and 16 GB RAM, using C++ Two Sum with 18 hidden test cases and 20 submissions per level. All submissions got the correct verdict (100/100 per setup).
 
| Setup (10 concurrent submissions) | Throughput | Median end-to-end time |
|---|---:|---:|
| Single process | 0.62 submissions/s | 13.6 s |
| 3 workers (3 instances) | 0.83 submissions/s | 10.6 s |
 
- Submit API responds in about **45 ms** (median), no matter how busy the workers are.
- Judging one submission takes about **3.5 s** (compile + 18 test cases).
- Warm container vs fresh container: **211 ms vs 626 ms** per run (about 3x faster).
- Redis: fetching a problem went from **30.9 ms to 22.0 ms** (median).
- Kafka alone does not make a single process faster. The gain comes from running more workers.
Benchmark scripts are in `server/benchmarks`.
 
---
 
## Tech Stack
 
**Frontend:** React + Vite  
**Backend:** Spring Boot  
**Database:** MySQL  
**Queue:** Apache Kafka  
**Cache:** Redis  
**Containerization:** Docker + Docker Compose  
**Authentication:** JWT  
**AI:** Gemini API  
**Languages Supported:** Python, Java, C++
 
---
 
## Installation
 
1. **Clone the repository**
```bash
git clone https://github.com/Karthikraju7/Online-Judge.git
cd Online-Judge
```
 
2. **Environment variables**
- Create `server/.env`:
```env
MYSQL_ROOT_PASSWORD=your_password
SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/online_judge
SPRING_DATASOURCE_USERNAME=root
SPRING_DATASOURCE_PASSWORD=your_password
JWT_SECRET=your_long_random_secret
MAIL_USERNAME=your_email
MAIL_PASSWORD=your_app_password
GEMINI_API_KEY=your_key
```
 
3. **Start MySQL, Kafka and Redis**
- Install Docker, then run:
```bash
cd server
docker compose up -d oj-mysql kafka redis
```
 
4. **Build the judge images**
- Build the three images used for execution: `judge-cpp`, `judge-java` and `judge-python` (from the Dockerfiles in the repo).
5. **Backend Setup**
- Install Java 17+ and Maven
- Run:
```bash
cd server
mvn spring-boot:run
```
 
6. **Frontend Setup**
- Install Node.js and npm
- Create `client/.env` with `VITE_API_URL=http://localhost:8080`
- Run:
```bash
cd client
npm install
npm run dev
```
 
---
 
## Running more workers (optional)
 
Start extra instances with a different worker id and port. Each one gets its own warm containers and joins the same Kafka consumer group.
 
```bash
JUDGE_WORKER_ID=w2 JUDGE_KAFKA_WORKERS=1 SERVER_PORT=8081 mvn spring-boot:run
JUDGE_WORKER_ID=w3 JUDGE_KAFKA_WORKERS=1 SERVER_PORT=8082 mvn spring-boot:run
```
 
On Windows PowerShell, set variables with `$env:NAME="value";` before the command.
