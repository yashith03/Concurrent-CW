# Concurrent-CW

Concurrent Programming coursework (6SENG006W, Java 21) containing both **CLI** (Java console) and **FullStack** (Java 21 + React/Vite) versions of two simulations:

1. **HospitalBookingSystem** — Northbridge Regional Health Trust appointment booking simulation using Virtual Threads, `ExecutorService`, `Callable`/`Future`, and `AtomicInteger`.
2. **LatePlateKitchen** — Northbridge Students’ Union kitchen simulation using `BlockingQueue`, `Runnable`, `Thread` start/`join`, `volatile` flags, `AtomicInteger`, and automatic Day/Night chef rotation.

## Demos

### Hospital Booking System
![Hospital Booking System Demo](FullStack/HospitalBookingSystem/hospital-booking-demo.gif)

### The Late Plate Kitchen
![The Late Plate Kitchen Demo](FullStack/LatePlateKitchen/late-plate-kitchen-demo.gif)

## Structure
```
concurrentCW/
  CLI/
    HospitalBookingSystem/    # Console-only Java 21 Maven project
    LatePlateKitchen/         # Console-only Java 21 Maven project
  FullStack/
    HospitalBookingSystem/    # Java 21 + JDK HttpServer + embedded React/Vite UI
    LatePlateKitchen/         # Java 21 + JDK HttpServer + embedded React/Vite UI
```

## Requirements
- **Java 21+** (for Virtual Threads)
- **Maven 3.9+** (bundled with NetBeans 24)
- **Node.js 22+ & npm** (optional — only needed to edit/rebuild the React frontends)

## Quick Run (FullStack)
In PowerShell inside each project folder:
```powershell
# Hospital Booking System (http://127.0.0.1:8082)
cd FullStack\HospitalBookingSystem
.\run.ps1

# Late Plate Kitchen (http://127.0.0.1:8081)
cd FullStack\LatePlateKitchen
.\run.ps1
```
*(No Node.js is required to run the packaged Java JARs.)*

## Features
- **HospitalBookingSystem (FullStack):**
  - Run simulations for 10, 10,000, 100,000, or 250,000+ patients.
  - Real-time stats, throughput chart, progress gauge, and Board/List views.
  - Server-side paginated Booking Activity (`GET /api/bookings/results`) backed by compact in-memory primitive arrays (~1 MB per 250,000 patients).
  - Floating **Live Java Terminal** (SSE `/api/logs/stream`) with navbar toggle, horizontal slide animation, progress milestones, and the last 60 booking records.
- **LatePlateKitchen (FullStack):**
  - Quick demonstration (2 × 12s) and custom simulation controls.
  - Live Pizza, Burger, and Noodle station cards, queue sizes, and Day/Night shift handover messages.
  - Floating **Live Java Terminal** streaming real order/chef/shift events.
- **Console Mode:** Pass `--console` to either FullStack JAR, or run the projects inside `CLI/`.

## Additional Technology Beyond Core Lectures
- **React 18 & Vite 5** (UI dashboards inside `FullStack/`)
- **JDK `com.sun.net.httpserver.HttpServer`** (embedded HTTP & SSE server, zero external Java dependencies)
