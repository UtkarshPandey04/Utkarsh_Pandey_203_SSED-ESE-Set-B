# Online Food Ordering System — Docker, Kubernetes, Prometheus & Grafana (SSED ESE Set B)

## 1. Project Introduction

This repository implements the containerization, Kubernetes orchestration, Prometheus metrics monitoring, Grafana visualization, and latency-based alerting solution for the **Online Food Ordering System ("Campus Eats")** as part of the **SSED ESE Set B** assignment.

Customers can browse the demo food menu stored in MySQL, place demo food orders via the Angular frontend (`Nginx` reverse-proxying `/api/` to Spring Boot), and persist orders into MySQL. The Spring Boot backend exposes `/health`, `/actuator/health`, and `/actuator/prometheus` endpoints scraped by Prometheus inside Kubernetes and visualized in Grafana.

---

## 2. Student Information

| Field | Details |
|---|---|
| **Student Name** | Utkarsh Pandey |
| **Section** | CSEAIML-C |
| **Enrollment Number** | 202401100400203 |
| **Assignment** | SSED ESE Set B |
| **Forked GitHub Repository** | https://github.com/UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B |

---

## 3. Technology Stack

| Layer | Technology |
|---|---|
| **Frontend** | Angular 18 (standalone application), TypeScript, Nginx (`nginx:1.27-alpine`) |
| **Backend** | Java 17, Spring Boot 3.3.5 (`spring-boot-starter-web`, `spring-boot-starter-jdbc`, `spring-boot-starter-actuator`) |
| **Metrics Instrumentation** | Micrometer (`micrometer-registry-prometheus`) |
| **Database** | MySQL 8.0 (`mysql:8.0`) with JDBC (`mysql-connector-j`) |
| **Containerization** | Docker (multi-stage builds) & Docker Compose |
| **Orchestration** | Kubernetes on Minikube (`v1.39.0`, Kubernetes `v1.37.0`) |
| **Monitoring** | Prometheus (`prom/prometheus:v2.54.1`) + `kube-state-metrics` (`v2.13.0`) |
| **Visualization & Alerting** | Grafana (`grafana/grafana:11.2.2`) |

---

## 4. Repository Structure

```text
.
├── .env.example
├── docker-compose.yml
├── README.md
├── REPORT.md
├── REPORT.pdf
├── backend/
│   ├── .dockerignore
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── java/edu/lab/food/
│       │   ├── FoodApiApplication.java
│       │   └── MenuController.java
│       └── resources/
│           └── application.properties
├── frontend/
│   ├── .dockerignore
│   ├── Dockerfile
│   ├── angular.json
│   ├── nginx.conf
│   ├── package.json
│   ├── tsconfig.app.json
│   ├── tsconfig.json
│   └── src/
│       ├── index.html
│       ├── main.ts
│       └── styles.css
├── k8s/
│   ├── 00-namespace.yaml
│   ├── 01-configmap.yaml
│   ├── 02-secret.yaml
│   ├── 03-database-pvc.yaml
│   ├── 04-database.yaml
│   ├── 05-backend.yaml
│   ├── 06-frontend.yaml
│   ├── 07-ingress.yaml
│   └── monitoring/
│       ├── 00-kube-state-metrics.yaml
│       ├── 01-prometheus.yaml
│       └── 02-grafana.yaml
├── prometheus/
│   ├── prometheus.yml
│   ├── grafana-dashboard.json
│   └── grafana-alert-rule.json
└── screenshots/
    ├── 01_initial_repository/
    ├── 02_docker/
    ├── 03_kubernetes/
    ├── 04_application_testing/
    ├── 05_prometheus/
    ├── 06_grafana/
    ├── 07_alerting/
    └── 08_final_verification/
```

---

## 5. System Architecture

```text
[Browser / User]
      |  HTTP (NodePort :30080 / port-forward :8088)
      v
[Frontend Pod: Nginx + Angular UI]  (food-ordering namespace)
      |  /api/* reverse-proxied -> http://backend:8080/api/
      v
[Backend Pod: Spring Boot 3.3.5]    (food-ordering namespace)
      |  JDBC -> mysql.food-ordering.svc.cluster.local:3306
      v
[MySQL Pod: mysql:8.0] <---> [PVC: mysql-pvc (1Gi RWO)]

[Prometheus Pod] (monitoring namespace)
      |-- scrapes --> backend.food-ordering.svc.cluster.local:8080/actuator/prometheus
      |-- scrapes --> kube-state-metrics.monitoring.svc.cluster.local:8080/metrics
      v
[Grafana Pod] (monitoring namespace)
      |-- Datasource: http://prometheus.monitoring.svc.cluster.local:9090
      |-- Dashboard: Food Ordering Application Performance
      |-- Alert Rule: High 95th Percentile HTTP Latency (> 1s for 2m)
```

---

## 6. Docker Implementation

### Frontend (`frontend/Dockerfile`)
- **Stage 1 (`build`)**: Uses `node:20-alpine`, installs dependencies (`npm install --no-audit --no-fund`), and compiles the Angular 18 production bundle (`npm run build` -> `/app/dist/food-ui/browser`).
- **Stage 2 (`runtime`)**: Uses `nginx:1.27-alpine`, copies `frontend/nginx.conf` to `/etc/nginx/conf.d/default.conf`, and copies the compiled Angular bundle into `/usr/share/nginx/html`.
- `nginx.conf` proxies `/api/` and `/actuator/` to `http://backend:8080/`.

### Backend (`backend/Dockerfile`)
- **Stage 1 (`build`)**: Uses `maven:3.9.9-eclipse-temurin-17-alpine`, caches dependencies (`mvn -B dependency:go-offline`), and packages `food-api-1.0.0.jar` (`mvn -B clean package -DskipTests`).
- **Stage 2 (`runtime`)**: Uses `eclipse-temurin:17-jre-alpine` and runs as a non-root user (`appuser`) on port `8080`.

### Build and Run with Docker Compose
```powershell
docker build -t food-ordering-frontend:1.0.0 ./frontend
docker build -t food-ordering-backend:1.0.0 ./backend
docker compose up -d
```
*(In `docker-compose.yml`, frontend is mapped to `http://localhost:8088` and backend to `http://localhost:8080`.)*

---

## 7. Docker Image Names and Registry Information

| Component | Local Image Name & Tag | Base / Runtime | Notes |
|---|---|---|---|
| **Frontend** | `food-ordering-frontend:1.0.0` | `nginx:1.27-alpine` (73.9 MB) | Loaded into Minikube via `minikube image load` |
| **Backend** | `food-ordering-backend:1.0.0` | `eclipse-temurin:17-jre-alpine` (373 MB) | Loaded into Minikube via `minikube image load` |
| **Database** | `mysql:8.0` | Official MySQL 8.0 | Loaded into Minikube via `minikube image load` |

To tag and push to Docker Hub after authenticating (`docker login`):
```powershell
docker tag food-ordering-frontend:1.0.0 <your-dockerhub-username>/food-ordering-frontend:1.0.0
docker tag food-ordering-backend:1.0.0 <your-dockerhub-username>/food-ordering-backend:1.0.0
docker push <your-dockerhub-username>/food-ordering-frontend:1.0.0
docker push <your-dockerhub-username>/food-ordering-backend:1.0.0
```

---

## 8. Kubernetes Architecture

All application resources are deployed in the `food-ordering` namespace (`k8s/`), and monitoring resources are deployed in the `monitoring` namespace (`k8s/monitoring/`):

| Resource | File | Purpose |
|---|---|---|
| Namespace | `k8s/00-namespace.yaml` | Isolates `food-ordering` workloads |
| ConfigMap | `k8s/01-configmap.yaml` | Stores `SERVER_PORT`, `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `SPRING_DATASOURCE_URL` |
| Secret | `k8s/02-secret.yaml` | Stores demo `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` (replace placeholders before production use) |
| PVC | `k8s/03-database-pvc.yaml` | Requests `1Gi` `ReadWriteOnce` persistent storage (`standard` StorageClass) |
| MySQL Deployment & Service | `k8s/04-database.yaml` | Runs `mysql:8.0` with `mysql-pvc` and ClusterIP `mysql:3306` |
| Backend Deployment & Service | `k8s/05-backend.yaml` | Runs `food-ordering-backend:1.0.0` with `wait-for-mysql` initContainer, CPU/memory requests & limits, `/health` liveness/readiness probes, and ClusterIP `backend:8080` |
| Frontend Deployment & Service | `k8s/06-frontend.yaml` | Runs `food-ordering-frontend:1.0.0` with CPU/memory requests & limits and NodePort `30080` |
| Ingress | `k8s/07-ingress.yaml` | Standard `networking.k8s.io/v1` Ingress routing `/api` and `/` |

---

## 9. Kubernetes Deployment Instructions

```powershell
# 1. Start Minikube and load local images
minikube start --driver=docker --cpus=2 --memory=3072
minikube image load food-ordering-frontend:1.0.0
minikube image load food-ordering-backend:1.0.0
minikube image load mysql:8.0
minikube image load busybox:1.36
minikube image load prom/prometheus:v2.54.1
minikube image load grafana/grafana:11.2.2
minikube image load registry.k8s.io/kube-state-metrics/kube-state-metrics:v2.13.0

# 2. Deploy application and monitoring manifests
kubectl apply -f k8s/ -f k8s/monitoring/

# 3. Verify rollouts
kubectl get pods -n food-ordering
kubectl get pods -n monitoring
kubectl get svc,pvc,cm,secret -n food-ordering

# 4. Port-forward services locally
kubectl port-forward -n food-ordering svc/frontend 8088:80
kubectl port-forward -n food-ordering svc/backend 8080:8080
kubectl port-forward -n monitoring svc/prometheus 9090:9090
kubectl port-forward -n monitoring svc/grafana 3000:3000
```

---

## 10. Environment Variables and Secret Configuration

- **Non-sensitive (`food-ordering-config` ConfigMap)**:
  - `SERVER_PORT=8080`
  - `MYSQL_HOST=mysql.food-ordering.svc.cluster.local`
  - `MYSQL_PORT=3306`
  - `MYSQL_DATABASE=food`
  - `SPRING_DATASOURCE_URL=jdbc:mysql://mysql.food-ordering.svc.cluster.local:3306/food?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true`
- **Sensitive (`food-ordering-secret` Secret)**:
  - `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` (injected via `secretKeyRef` into `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`).

---

## 11. Prometheus Configuration

- Spring Boot Actuator & Micrometer Prometheus registry are enabled in `backend/pom.xml` and `backend/src/main/resources/application.properties`:
  - `management.endpoints.web.exposure.include=health,info,prometheus`
  - `management.endpoint.health.probes.enabled=true`
  - `management.prometheus.metrics.export.enabled=true`
  - `management.metrics.distribution.percentiles-histogram.http.server.requests=true`
- `prometheus/prometheus.yml` configures two scrape jobs (`15s` interval):
  - `food-ordering-spring`: scrapes `backend.food-ordering.svc.cluster.local:8080` at `/actuator/prometheus`
  - `kube-state-metrics`: scrapes `kube-state-metrics.monitoring.svc.cluster.local:8080` at `/metrics`

---

## 12. PromQL Queries and Explanations

1. **HTTP Request Rate**
   ```promql
   sum(rate(http_server_requests_seconds_count[5m]))
   ```
   Calculates the total per-second rate of HTTP requests across all endpoints and status codes over a 5-minute rolling window.

2. **95th Percentile HTTP Response Latency**
   ```promql
   histogram_quantile(
     0.95,
     sum by (le) (
       rate(http_server_requests_seconds_bucket[5m])
     )
   )
   ```
   Aggregates the per-bucket request rates across all labels except `le` (upper bound) and estimates the 95th percentile response duration in seconds. Requires `percentiles-histogram.http.server.requests=true`.

3. **HTTP 5xx Error Rate**
   ```promql
   sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
   ```
   Measures the per-second rate of server-side `5xx` errors over the last 5 minutes. Returns an empty vector when no 5xx responses have been recorded (`or vector(0)` is appended in Grafana so the panel displays a continuous `0` baseline).

---

## 13. Grafana Dashboard Details

- **Datasource**: `Prometheus` (`http://prometheus.monitoring.svc.cluster.local:9090`), provisioned via `k8s/monitoring/02-grafana.yaml`.
- **Dashboard Name**: `Food Ordering Application Performance` (exported to [prometheus/grafana-dashboard.json](prometheus/grafana-dashboard.json)).
- **Panels**:
  1. **HTTP Request Rate Over Time** (Time series, `reqps`)
  2. **95th Percentile HTTP Response Latency** (Time series with 0.5s / 1.0s thresholds, `s`)
  3. **HTTP 5xx Response Rate** (Time series, `reqps`)
  4. **Backend Pod Availability & Readiness** (Stat panel using `kube_pod_status_ready{namespace="food-ordering", pod=~"backend-.*", condition="true"}`)

---

## 14. Alerting Configuration

- **Rule Name**: `High 95th Percentile HTTP Latency (> 1s for 2m)` (exported to [prometheus/grafana-alert-rule.json](prometheus/grafana-alert-rule.json)).
- **Evaluation Group / Interval**: `latency-alerts`, evaluated every `10s`.
- **Pending Period (`for`)**: `2m` (2 consecutive minutes).
- **Queries & Condition**:
  - `A`: `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))`
  - `B`: `sum(rate(http_server_requests_seconds_count[5m]))`
  - `C` (Math): `$A > 1 && $B > 0.05` — prevents false positives when traffic is absent or negligible (`<= 0.05 req/s`).
- **Controlled Demonstration**: Invoked `/api/menu?delayMs=1500` continuously for >2.5 minutes, observing the alert transition from `Normal` -> `Pending` (`1.63s` p95) -> `Firing`.

---

## 15. Application Testing

- **Frontend UI**: Loaded `http://localhost:8088` in Edge; rendered all 3 MySQL-backed menu items (`Margherita Pizza`, `Veg Burger`, `Pasta Alfredo`).
- **Demo Order Submission**: Clicked **Place demo order**; received `Demo order received — FOOD-...`.
- **MySQL Persistence**: Executed `SELECT id, order_id, item_names, total_amount, created_at FROM orders;` inside the `mysql` Pod and confirmed rows persisted on `mysql-pvc`.

---

## 16. Screenshots and Evidence

All evidence screenshots are organized under [screenshots/](screenshots/):
- `screenshots/01_initial_repository/` — repository structure and git remote/branch verification
- `screenshots/02_docker/` — Dockerfiles, image builds, `docker images`, `docker compose ps`, health/API/MySQL checks
- `screenshots/03_kubernetes/` — namespaces, pods, deployments, services/endpoints, PVC, ConfigMap/Secret, pod logs/events
- `screenshots/04_application_testing/` — Angular UI menu load, order submission, backend API JSON, MySQL pod persistence
- `screenshots/05_prometheus/` — Actuator health, `/actuator/prometheus`, targets `UP`, and all 3 PromQL queries
- `screenshots/06_grafana/` — Grafana login, Prometheus datasource, full dashboard, individual panels, exported JSON
- `screenshots/07_alerting/` — alert rule list, edit/condition config, `Pending` state, `Firing` state, latency spike graph
- `screenshots/08_final_verification/` — final cluster & git status verification

---

## 17. Troubleshooting

- **Missing `_bucket` metrics in Prometheus**: Ensure `management.metrics.distribution.percentiles-histogram.http.server.requests=true` is set in `application.properties`.
- **MySQL not ready when backend starts**: `k8s/05-backend.yaml` uses a `wait-for-mysql` initContainer and `spring.datasource.hikari.initialization-fail-timeout=60000`.
- **Port 80 already in use on host**: Port-forward frontend to `8088:80` or access Minikube NodePort `30080`.

---

## 18. Cleanup Commands

```powershell
# Stop port-forwards if running, then remove Kubernetes namespaces
kubectl delete -f k8s/monitoring/
kubectl delete -f k8s/
# Optional: stop Minikube
minikube stop
```
