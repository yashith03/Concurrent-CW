# HospitalBookingSystem

Northbridge Regional Health Trust — Concurrent Patient Booking Simulation (6SENG006W Coursework).

## Requirements
- **Java 21+** (this machine uses `$HOME\.jdks\openjdk-23.0.2` targeting release 21; default shell Java 17 does not support Virtual Threads)
- **Maven 3.9+** (bundled with NetBeans 24)
- **Node.js 22+ & npm** (only required if editing/rebuilding the React frontend — not required to run the packaged Java JAR)

## Project Structure
```
HospitalBookingSystem/
  pom.xml
  frontend/                 # React + Vite development project
  src/main/java/            # Java 21 backend & built-in HttpServer
  src/main/resources/web/   # Built static frontend served by Java
```

## Build & Run (Java Submission Mode — no Node.js needed)
```powershell
$env:JAVA_HOME = "$HOME\.jdks\openjdk-23.0.2"
& 'C:\Program Files\NetBeans-24\netbeans\java\maven\bin\mvn.cmd' clean package
& "$env:JAVA_HOME\bin\java.exe" -jar target\HospitalBookingSystem-1.0-SNAPSHOT.jar
```
Then open `http://127.0.0.1:8080` in your browser.

To run the **original console mode**:
```powershell
& "$env:JAVA_HOME\bin\java.exe" -jar target\HospitalBookingSystem-1.0-SNAPSHOT.jar --console
```

## Frontend Development Mode
Start the Java backend on port `8080` as above, then in a second terminal:
```powershell
cd frontend
npm install
npm run dev
```
Open `http://127.0.0.1:5173`. Vite proxies `/api` requests to `http://127.0.0.1:8080`.

To rebuild the embedded frontend for Java submission:
```powershell
cd frontend
npm run build
Copy-Item -Recurse -Force dist\* ..\src\main\resources\web\
```

## API Endpoints
- `POST /api/bookings/run` — starts a new simulation (`{ "patientCount": 10000, "showDetails": true }`). Returns `409 Conflict` if a run is already active.
- `GET /api/bookings/status?page=0&pageSize=10&filter=all&search=` — returns live summary statistics and a bounded, paginated sample of individual results (max 2,000 kept in memory for UI responsiveness).

## Concurrency Mechanisms Used
- `Callable<Boolean>` (`BookingTask`)
- `Future<Boolean>` (`NewBookingSystem`)
- `ExecutorService` with `Executors.newVirtualThreadPerTaskExecutor()` (Virtual Threads, Java 21)
- `AtomicInteger` (`BookingStats` success/failure counters)
- `AtomicBoolean` (`HospitalWebServer` to prevent overlapping simulation runs)

## Additional Technology Beyond Lecture Materials
- **React 18 & Vite 5**: used only for the browser UI dashboard.
- **JDK `com.sun.net.httpserver.HttpServer`**: used to serve the built frontend and expose local JSON API endpoints without Spring Boot or external servers.
