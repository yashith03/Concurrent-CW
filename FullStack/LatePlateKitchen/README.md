# LatePlateKitchen

The Late Plate Kitchen — Northbridge Students’ Union Concurrent Kitchen Simulation (6SENG006W Coursework).

## Requirements
- **Java 21+** (this machine uses `$HOME\.jdks\openjdk-23.0.2` targeting release 21)
- **Maven 3.9+** (bundled with NetBeans 24)
- **Node.js 22+ & npm** (only required if editing/rebuilding the React frontend — not required to run the packaged Java JAR)

## Project Structure
```
LatePlateKitchen/
  pom.xml
  frontend/                 # React + Vite development project
  src/main/java/            # Java 21 backend & built-in HttpServer
  src/main/resources/web/   # Built static frontend served by Java
```

## Build & Run (Java Submission Mode — no Node.js needed)
```powershell
$env:JAVA_HOME = "$HOME\.jdks\openjdk-23.0.2"
& 'C:\Program Files\NetBeans-24\netbeans\java\maven\bin\mvn.cmd' clean package
& "$env:JAVA_HOME\bin\java.exe" -jar target\LatePlateKitchen-1.0-SNAPSHOT.jar
```
Then open `http://127.0.0.1:8081` in your browser.

To run the **original console mode**:
```powershell
& "$env:JAVA_HOME\bin\java.exe" -jar target\LatePlateKitchen-1.0-SNAPSHOT.jar --console
```

## Frontend Development Mode
Start the Java backend on port `8081` as above, then in a second terminal:
```powershell
cd frontend
npm install
npm run dev
```
Open `http://127.0.0.1:5174`. Vite proxies `/api` requests to `http://127.0.0.1:8081`.

To rebuild the embedded frontend for Java submission:
```powershell
cd frontend
npm run build
Copy-Item -Recurse -Force dist\* ..\src\main\resources\web\
```

## API Endpoints
- `POST /api/kitchen/run` — starts a simulation (`{ "numberOfShifts": 2, "secondsPerShift": 12 }`). Returns `409 Conflict` if a run is already active.
- `GET /api/kitchen/status` — returns live shift state, Pizza/Burger/Noodle chef status & queue sizes, incoming/completed/on-time/late statistics, handover messages, and a bounded event log (latest 60 events).

## Concurrency Mechanisms Used
- `BlockingQueue` (`ArrayBlockingQueue<>(100)` per station in `Kitchen`)
- `Runnable` (`Chef` and `OrderGenerator`)
- `Thread` start and `join` (`ShiftManager`)
- `volatile` stop/drain flags (`Chef`, `OrderGenerator`)
- `AtomicInteger` (`KitchenStats` incoming, completed, and on-time counters)
- `AtomicBoolean` (`KitchenWebServer` to prevent overlapping simulation runs)

## Additional Technology Beyond Lecture Materials
- **React 18 & Vite 5**: used only for the browser UI dashboard.
- **JDK `com.sun.net.httpserver.HttpServer`**: used to serve the built frontend and expose local JSON API endpoints without Spring Boot or external servers.
