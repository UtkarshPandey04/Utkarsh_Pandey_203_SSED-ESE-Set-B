# SSED ESE Set B — Final Assignment Report

<div align="center">

## Deployment and Performance Monitoring of an Online Food Ordering System in Kubernetes

| Particular | Details |
|---|---|
| **Assignment** | SSED ESE Set B |
| **Course / Subject** | Software Systems Engineering & DevOps (SSED) |
| **Student Name** | Utkarsh Pandey |
| **Section** | CSEAIML-C |
| **Enrollment Number** | 202401100400203 |
| **Forked Repository** | https://github.com/UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B |
| **Pull Request URL** | https://github.com/atindeRR/SSED-ESE-Set-B/pull/83 |
| **Branch** | `feat/food-ordering-k8s-monitoring` |
| **Date** | December 18, 2026 |

</div>

---

## 1. Abstract

This report documents the end-to-end containerization, Kubernetes orchestration, Prometheus instrumentation, Grafana dashboarding, and latency-based alerting implementation for the **Online Food Ordering System ("Campus Eats")** provided in the SSED ESE Set B baseline. Starting from an incomplete starter repository containing empty Dockerfiles, empty Kubernetes manifests, and an in-memory Spring Boot menu controller, the application was enhanced with real MySQL 8.0 persistence via Spring JDBC, packaged into optimized multi-stage Docker images (`nginx:1.27-alpine` and `eclipse-temurin:17-jre-alpine`), and deployed into a local Minikube Kubernetes cluster under the `food-ordering` namespace. Full observability was established in the `monitoring` namespace using Prometheus (`v2.54.1`), `kube-state-metrics` (`v2.13.0`), and Grafana (`11.2.2`), including a 4-panel **Food Ordering Application Performance** dashboard and a **High 95th Percentile HTTP Latency (> 1s for 2m)** alert rule verified through a controlled high-latency traffic test from `Normal` -> `Pending` -> `Firing`.

---

## 2. Problem Statement

A food delivery platform requires a reliable, containerized microservices deployment of its Online Food Ordering System capable of:
1. Serving an Angular web interface where customers can load a food menu and submit demo orders.
2. Persisting menu items and submitted orders in a stateful MySQL database backed by persistent Kubernetes storage.
3. Running cleanly inside Kubernetes with isolated namespaces, ConfigMaps, Secrets, CPU/memory resource limits, and `/health` liveness and readiness probes.
4. Exposing real-time HTTP traffic, latency histogram buckets, and server error metrics via Spring Boot Actuator and Micrometer for scraping by Prometheus, visualization in Grafana, and automated alerting when 95th percentile response latency exceeds 1 second for 2 consecutive minutes.

---

## 3. Project Objectives

- **Q1 (Docker & Kubernetes)**:
  - Inspect and complete multi-stage Dockerfiles for the Angular frontend and Spring Boot backend.
  - Configure MySQL database connectivity via environment variables and verify real order persistence.
  - Author complete Kubernetes YAML manifests in `k8s/` (`food-ordering` namespace, Deployments, ClusterIP/NodePort Services, Ingress, ConfigMap, Secret, PVC, resource requests/limits, `/health` probes).
  - Deploy and verify all components on Minikube.
- **Q2 (Prometheus, Grafana & Alerting)**:
  - Enable Spring Boot Actuator, Micrometer Prometheus registry, and HTTP latency histogram buckets.
  - Configure Prometheus to scrape the `backend` Service across namespaces and verify `UP` target status.
  - Execute and interpret the three required PromQL queries (Request Rate, p95 Latency, 5xx Error Rate).
  - Build and export the 4-panel **Food Ordering Application Performance** Grafana dashboard (`prometheus/grafana-dashboard.json`).
  - Configure and demonstrate a Grafana alert rule (`> 1s` p95 latency for `2m` with a minimum-traffic guard).

---

## 4. Technology Stack

| Component | Technology & Version | Role |
|---|---|---|
| Frontend | Angular 18, TypeScript 5.5, Nginx `1.27-alpine` | Single-page UI (`Campus Eats`) and reverse proxy for `/api/` & `/actuator/` |
| Backend | Java 17, Spring Boot 3.3.5, Spring JDBC | REST API (`/api/menu`, `/api/orders`, `/health`), MySQL persistence |
| Metrics | Spring Boot Actuator + Micrometer Prometheus | Exposes `/actuator/health` and `/actuator/prometheus` with `_bucket` histograms |
| Database | MySQL `8.0` | Stores `menu_items` and `orders` tables on PersistentVolumeClaim |
| Containers | Docker `29.9.3`, Docker Compose | Multi-stage image builds and local stack verification |
| Kubernetes | Minikube `v1.39.0` (Kubernetes `v1.37.0`) | Cluster orchestration for `food-ordering` and `monitoring` namespaces |
| Monitoring | Prometheus `v2.54.1`, `kube-state-metrics` `v2.13.0` | Scrapes Spring Boot and Kubernetes pod readiness metrics |
| Visualization | Grafana `11.2.2` | Dashboards and unified alerting |

---

## 5. Existing Repository Analysis

Inspection of the forked baseline repository (`UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B`) revealed:
- **Existing working baseline**:
  - `frontend/src/main.ts`, `angular.json`, `package.json`, `nginx.conf` (already configured to proxy `/api/` and `/actuator/` to `http://backend:8080/`).
  - `backend/pom.xml` (already included `spring-boot-starter-web`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, `spring-boot-starter-jdbc`, `mysql-connector-j`).
  - `backend/src/main/resources/application.properties` (exposed `health,info,prometheus` and read `SPRING_DATASOURCE_*` env vars).
  - `.env.example` and starter `prometheus/prometheus.yml`.
- **Empty / Missing files**:
  - `frontend/Dockerfile`, `backend/Dockerfile`, `docker-compose.yml`, and all 8 files in `k8s/` were 0-byte empty placeholders.
- **Functional gaps fixed**:
  1. `MenuController.java` previously kept menu items in an in-memory `CopyOnWriteArrayList` and did not store orders in MySQL. It was updated to initialize `menu_items` and `orders` tables in MySQL via `JdbcTemplate`, query `/api/menu` from MySQL, persist `POST /api/orders` rows into `orders`, expose `GET /api/orders`, check `SELECT 1` in `/health`, and accept an optional capped `?delayMs=` query parameter on `/api/menu` for controlled Q2 latency testing.
  2. `application.properties` lacked `management.metrics.distribution.percentiles-histogram.http.server.requests=true`, which is required by Micrometer to emit `http_server_requests_seconds_bucket` series for `histogram_quantile(0.95, ...)`.
  3. `frontend/angular.json` uses the Angular 18 `application` builder, which emits browser artifacts to `dist/food-ui/browser/` rather than `dist/food-ui/`.
  4. `prometheus/prometheus.yml` targeted `backend:8080`; updated to `backend.food-ordering.svc.cluster.local:8080` for cross-namespace Kubernetes scraping and added `kube-state-metrics`.

---

## 6. System Architecture

```text
+--------------------+         NodePort 30080 / PF :8088         +----------------------------------+
|  User / Browser    | ----------------------------------------> |  Frontend Pod (nginx:1.27-alpine)|
+--------------------+                                           |  Angular 18 Static Bundle        |
                                                                 +----------------+-----------------+
                                                                                  | /api/* -> backend:8080
                                                                                  v
+--------------------+     JDBC (mysql.food-ordering.svc:3306)   +----------------------------------+
| MySQL 8.0 Pod      | <---------------------------------------- | Backend Pod (Spring Boot 3.3.5)  |
| PVC: mysql-pvc 1Gi |                                           | /api/menu, /api/orders, /health  |
+--------------------+                                           | /actuator/prometheus             |
                                                                 +----------------+-----------------+
                                                                                  ^
                                                   Scrape every 15s               |
                                                                 +----------------+-----------------+
+--------------------+     PromQL Datasource (:9090)             | Prometheus Pod (monitoring ns)   |
| Grafana Pod (:3000)| ----------------------------------------> | + kube-state-metrics (:8080)     |
| Dashboard + Alert  |                                           +----------------------------------+
+--------------------+
```

---

## 7. Q1: Docker Containerization

### 7.1 Frontend Multi-Stage Dockerfile (`frontend/Dockerfile`)
- **Stage 1 (`node:20-alpine`)**: Copies `package*.json`, runs `npm install --no-audit --no-fund`, copies source files, and runs `npm run build` producing `/app/dist/food-ui/browser`.
- **Stage 2 (`nginx:1.27-alpine`)**: Cleans default static files, copies `nginx.conf` to `/etc/nginx/conf.d/default.conf`, copies `/app/dist/food-ui/browser` to `/usr/share/nginx/html`, and exposes port `80`.
- **Final image**: `food-ordering-frontend:1.0.0` (**73.9 MB**).

### 7.2 Backend Multi-Stage Dockerfile (`backend/Dockerfile`)
- **Stage 1 (`maven:3.9.9-eclipse-temurin-17-alpine`)**: Downloads Maven dependencies offline (`mvn -B dependency:go-offline`) and builds `/app/target/food-api-1.0.0.jar` (`mvn -B clean package -DskipTests`).
- **Stage 2 (`eclipse-temurin:17-jre-alpine`)**: Creates a non-root user `appuser`, copies only `app.jar`, and runs `java -jar /app/app.jar` on port `8080`.
- **Final image**: `food-ordering-backend:1.0.0` (**373 MB**).

### 7.3 Docker Verification & Registry Preparation
Both containers and `mysql:8.0` were verified using `docker compose up -d` (frontend on `8088:80`, backend on `8080:8080`):
- `GET http://localhost:8080/health` returned `{"status":"ok","database":"up"}`.
- `GET http://localhost:8088/api/menu` (through Nginx proxy) returned 3 items from MySQL.
- `POST http://localhost:8088/api/orders` persisted order `FOOD-1797584187748` into MySQL `orders` table.
- Both images were loaded into Minikube (`minikube image load`). *(Note: Pushing to Docker Hub requires `docker login` with your Docker Hub credentials and running `docker tag` / `docker push`.)*

---

## 8. Q1: Kubernetes Deployment

All manifests are organized under `k8s/`:
- **Namespace (`00-namespace.yaml`)**: `food-ordering`.
- **ConfigMap (`01-configmap.yaml`)**: `food-ordering-config` holding `SERVER_PORT=8080`, `MYSQL_HOST=mysql.food-ordering.svc.cluster.local`, `MYSQL_PORT=3306`, `MYSQL_DATABASE=food`, and `SPRING_DATASOURCE_URL`.
- **Secret (`02-secret.yaml`)**: `food-ordering-secret` (`Opaque`) storing `MYSQL_USER`, `MYSQL_PASSWORD`, and `MYSQL_ROOT_PASSWORD` (demo placeholder values matching `.env.example`, never exposed in logs or screenshots).
- **PersistentVolumeClaim (`03-database-pvc.yaml`)**: `mysql-pvc` requesting `1Gi` (`ReadWriteOnce`), bound automatically to Minikube's `standard` StorageClass (`pvc-9195c621-4510-4d2c-8dd7-f9cb5569f3c3`).
- **MySQL (`04-database.yaml`)**: Deployment (`Recreate` strategy) + ClusterIP Service (`mysql:3306`) with `mysqladmin ping` probes.
- **Backend (`05-backend.yaml`)**: Deployment (`wait-for-mysql` initContainer, CPU `200m`/`500m`, Memory `256Mi`/`512Mi`, readiness & liveness probes on `/health` port `8080`) + ClusterIP Service (`backend:8080`).
- **Frontend (`06-frontend.yaml`)**: Deployment (CPU `50m`/`200m`, Memory `64Mi`/`128Mi`, `/` probes) + NodePort Service (`80:30080`).
- **Ingress (`07-ingress.yaml`)**: `food-ordering-ingress` routing `/api` and `/` for `food-ordering.local`.

### Deployment & Functional Verification
- All Pods in `food-ordering` (`mysql`, `backend`, `frontend`) and `monitoring` (`prometheus`, `grafana`, `kube-state-metrics`) reached `1/1 Running` with `0` restarts.
- Opening the Angular app via `http://localhost:8088` loaded all 3 menu items from MySQL.
- Clicking **Place demo order** on Margherita Pizza submitted `POST /api/orders` and returned `Demo order received — FOOD-1797585419078`.
- Querying MySQL inside the Pod (`kubectl exec -n food-ordering deployment/mysql -- mysql ...`) confirmed row `1 | FOOD-1797585419078 | Margherita Pizza | 249` persisted on `mysql-pvc`.

---

## 9. Q2: Prometheus Monitoring

- **Endpoints Verified**: `/actuator/health` (`{"status":"UP","groups":["liveness","readiness"]}`) and `/actuator/prometheus` (emitting `http_server_requests_seconds_bucket`, `_count`, `_sum`, JVM, HikariCP metrics).
- **Prometheus Deployment (`k8s/monitoring/01-prometheus.yaml`)**: Deployed in `monitoring` namespace (`NodePort 30090`, port-forwarded to `localhost:9090`).
- **Target Verification**: Both `food-ordering-spring` (`http://backend.food-ordering.svc.cluster.local:8080/actuator/prometheus`) and `kube-state-metrics` (`http://kube-state-metrics.monitoring.svc.cluster.local:8080/metrics`) reported **`UP`**.

### Executed PromQL Queries & Explanations

1. **Query 1 — HTTP Request Rate**:
   ```promql
   sum(rate(http_server_requests_seconds_count[5m]))
   ```
   Computes the aggregate per-second rate of HTTP requests served by Spring Boot across all endpoints and status codes over a 5-minute window (observed ~`0.37 req/s` during traffic generation).

2. **Query 2 — 95th Percentile HTTP Response Latency**:
   ```promql
   histogram_quantile(
     0.95,
     sum by (le) (
       rate(http_server_requests_seconds_bucket[5m])
     )
   )
   ```
   Sums the rate of observations in each histogram bucket (`le`) across all requests and interpolates the 95th percentile response duration in seconds (observed ~`0.09s` under normal load and `1.63s` during controlled latency testing).

3. **Query 3 — HTTP 5xx Error Rate**:
   ```promql
   sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
   ```
   Filters `http_server_requests_seconds_count` for `5xx` HTTP status codes and calculates their per-second rate. Returned an empty query result because zero server errors occurred during healthy operation.

---

## 10. Q2: Grafana Dashboard

- **Datasource**: `Prometheus` (`http://prometheus.monitoring.svc.cluster.local:9090`), provisioned via `k8s/monitoring/02-grafana.yaml`.
- **Dashboard Title**: `Food Ordering Application Performance` (UID: `food-ordering-perf`), exported to `prometheus/grafana-dashboard.json`.
- **Panels Implemented**:
  1. **HTTP Request Rate Over Time** (`reqps` time series)
  2. **95th Percentile HTTP Response Latency** (`s` time series with `0.5s` warning / `1.0s` critical thresholds)
  3. **HTTP 5xx Response Rate** (`reqps` time series using `or vector(0)` to render a zero baseline)
  4. **Backend Pod Availability & Readiness** (Stat panel powered by `kube-state-metrics`: `sum(kube_pod_status_ready{namespace="food-ordering", pod=~"backend-.*", condition="true"})`, displaying `1 / 1 Ready`)

---

## 11. Q2: Grafana Alerting

- **Rule Name**: `High 95th Percentile HTTP Latency (> 1s for 2m)` (exported to `prometheus/grafana-alert-rule.json`).
- **Evaluation Group & Interval**: `latency-alerts`, evaluated every `10s`.
- **Pending Period (`for`)**: `2m` (2 consecutive minutes).
- **Queries & Minimum-Traffic Guard**:
  - **A**: `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))`
  - **B**: `sum(rate(http_server_requests_seconds_count[5m]))`
  - **C (Alert Condition)**: `$A > 1 && $B > 0.05` — avoids false alerts when request rate is zero or negligible.
- **Controlled Demonstration**:
  - Baseline status: `Normal`.
  - Sent 90 controlled requests to `http://localhost:8088/api/menu?delayMs=1500` over 2m 42s.
  - Observed rule enter **`Pending`** with `p95 = 1.63002s` and `rate = 0.49848 req/s`.
  - After sustaining `> 1s` for the full `2m` pending period, the rule transitioned to **`Firing`**.

---

## 12. Screenshots and Evidence

### Repository & Docker (Q1)
| Screenshot | Description |
|---|---|
| `screenshots/01_initial_repository/01_repository_structure.png` | Forked repository remote, feature branch, and file tree |
| `screenshots/02_docker/02_frontend_dockerfile.png` | Multi-stage Angular + Nginx Dockerfile |
| `screenshots/02_docker/03_backend_dockerfile.png` | Multi-stage Maven + Temurin JRE 17 Dockerfile |
| `screenshots/02_docker/04_frontend_image_build.png` | Successful frontend Docker build output |
| `screenshots/02_docker/05_backend_image_build.png` | Successful backend Maven package & Docker build |
| `screenshots/02_docker/05b_docker_images.png` | `docker images` listing all built and pulled images |
| `screenshots/02_docker/06_docker_containers.png` | `docker compose ps` showing healthy containers |
| `screenshots/02_docker/07_docker_health_logs.png` | Health endpoints, Nginx proxy API calls, MySQL row, backend logs |

![Frontend Dockerfile](screenshots/02_docker/02_frontend_dockerfile.png)
![Backend Dockerfile](screenshots/02_docker/03_backend_dockerfile.png)
![Docker Containers](screenshots/02_docker/06_docker_containers.png)

### Kubernetes Deployment & Application Testing (Q1)
| Screenshot | Description |
|---|---|
| `screenshots/03_kubernetes/01_k8s_namespaces.png` | `kubectl get namespaces` (`food-ordering` and `monitoring`) |
| `screenshots/03_kubernetes/02_k8s_pods.png` | All Pods `1/1 Running` in both namespaces |
| `screenshots/03_kubernetes/03_k8s_deployments.png` | Deployments ready (`backend`, `frontend`, `mysql`) |
| `screenshots/03_kubernetes/04_k8s_services.png` | Services (`NodePort 30080`, `ClusterIP`) and endpoints |
| `screenshots/03_kubernetes/05_k8s_pvc.png` | `mysql-pvc` Bound (`1Gi`, `standard`) |
| `screenshots/03_kubernetes/06_k8s_configmap_secret.png` | ConfigMap & Secret existence (values redacted) |
| `screenshots/03_kubernetes/07_k8s_pod_logs_events.png` | Backend pod startup logs and namespace events |
| `screenshots/04_application_testing/01_frontend_application_menu.png` | Campus Eats Angular UI with 3 menu items loaded |
| `screenshots/04_application_testing/02_demo_order_submitted.png` | Submitted demo order (`FOOD-1797585419078`) confirmation |
| `screenshots/04_application_testing/03_backend_api_response.png` | Backend REST JSON responses (`/health`, `/api/menu`, `/api/orders`) |
| `screenshots/04_application_testing/04_mysql_persistence.png` | `mysql` Pod `SELECT` confirming persisted order |

![Kubernetes Pods](screenshots/03_kubernetes/02_k8s_pods.png)
![Frontend Menu](screenshots/04_application_testing/01_frontend_application_menu.png)
![Demo Order Submitted](screenshots/04_application_testing/02_demo_order_submitted.png)
![MySQL Persistence](screenshots/04_application_testing/04_mysql_persistence.png)

### Prometheus, Grafana & Alerting (Q2)
| Screenshot | Description |
|---|---|
| `screenshots/05_prometheus/01_actuator_health.png` | Spring Boot `/actuator/health` (`UP`, liveness/readiness) |
| `screenshots/05_prometheus/02_actuator_prometheus_metrics.png` | Micrometer `/actuator/prometheus` output |
| `screenshots/05_prometheus/03_prometheus_targets.png` | Prometheus targets (`food-ordering-spring` and `kube-state-metrics` `UP`) |
| `screenshots/05_prometheus/04_promql_request_rate.png` | PromQL Query 1: HTTP request rate |
| `screenshots/05_prometheus/05_promql_latency_p95.png` | PromQL Query 2: 95th percentile HTTP latency |
| `screenshots/05_prometheus/06_promql_5xx_errors.png` | PromQL Query 3: HTTP 5xx error rate |
| `screenshots/06_grafana/01_grafana_login.png` | Grafana login interface |
| `screenshots/06_grafana/02_grafana_datasource_prometheus.png` | Prometheus data source configuration |
| `screenshots/06_grafana/03_grafana_dashboard_full.png` | Complete 4-panel **Food Ordering Application Performance** dashboard |
| `screenshots/06_grafana/04_grafana_panel_1.png` .. `_4.png` | Individual panel views (1–4) |
| `screenshots/06_grafana/05_grafana_dashboard_json.png` | Exported `prometheus/grafana-dashboard.json` |
| `screenshots/07_alerting/01_grafana_alert_list.png` | Alert rule list (`Normal` baseline) |
| `screenshots/07_alerting/02_grafana_alert_rule_edit.png` | Alert rule configuration & evaluation group (`10s`, `2m`) |
| `screenshots/07_alerting/03_grafana_alert_rule_details.png` | Alert rule details (`Pending period: 2m`, `NoData: OK`) |
| `screenshots/07_alerting/04_alert_status_pending_list.png` | Alert list showing `1 pending` |
| `screenshots/07_alerting/05_alert_status_pending_view.png` | Alert view showing `Pending` (`p95 = 1.63s`) |
| `screenshots/07_alerting/06_alert_status_firing_list.png` | Alert list showing `1 firing` |
| `screenshots/07_alerting/07_alert_status_firing_view.png` | Alert view confirming `Firing` after 2m pending window |
| `screenshots/06_grafana/03b_grafana_dashboard_latency_spike.png` | Dashboard showing latency spike exceeding 1s threshold |
| `screenshots/08_final_verification/01_final_verification.png` | Final Kubernetes & Git repository verification |

![Prometheus Targets](screenshots/05_prometheus/03_prometheus_targets.png)
![Grafana Dashboard](screenshots/06_grafana/03_grafana_dashboard_full.png)
![Grafana Alert Pending](screenshots/07_alerting/05_alert_status_pending_view.png)
![Grafana Alert Firing](screenshots/07_alerting/07_alert_status_firing_view.png)

---

## 13. Challenges and Solutions

1. **Missing Histogram Buckets in Spring Boot 3**: By default, Micrometer does not publish `http_server_requests_seconds_bucket`. Fixed by setting `management.metrics.distribution.percentiles-histogram.http.server.requests=true` in `application.properties`.
2. **Angular 18 Output Path**: Angular 18's `application` builder places compiled browser assets under `dist/food-ui/browser/` rather than `dist/food-ui/`. Updated `frontend/Dockerfile` accordingly.
3. **In-Memory Baseline Controller**: The starter `MenuController.java` did not store orders in MySQL. Implemented `JdbcTemplate` schema creation, menu seeding, order insertion, and `/health` DB verification.
4. **Host Port 80 Conflict**: Another container on the workstation was already bound to port `80`. Mapped Docker Compose and Kubernetes port-forwarding to port `8088` while keeping NodePort `30080` in Kubernetes.

---

## 14. Final Verification Checklist

| Requirement | Status |
|---|---|
| Forked repository used on feature branch | Completed & Verified |
| Multi-stage Frontend & Backend Dockerfiles | Completed & Verified |
| Docker images built & tested with MySQL | Completed & Verified |
| Docker Hub remote push | Pending user `docker login` / push |
| `food-ordering` Namespace, Deployments, Services, PVC, ConfigMap, Secret | Completed & Verified |
| CPU/Memory limits & `/health` liveness/readiness probes | Completed & Verified |
| Live UI menu load, demo order, & MySQL row persistence | Completed & Verified |
| `/actuator/prometheus` & Prometheus target `UP` | Completed & Verified |
| 3 PromQL queries executed & explained | Completed & Verified |
| 4-panel Grafana dashboard & `grafana-dashboard.json` export | Completed & Verified |
| Grafana alert rule (`> 1s` p95 for `2m`) & Firing demo | Completed & Verified |
| `README.md`, `REPORT.md`, `REPORT.pdf`, and `screenshots/` | Completed & Verified |
| GitHub Pull Request ([#83](https://github.com/atindeRR/SSED-ESE-Set-B/pull/83)) | Submitted & Conflict-Free |

---

## 15. Conclusion

The Online Food Ordering System has been successfully containerized, orchestrated on Minikube Kubernetes with persistent MySQL storage, monitored end-to-end with Prometheus and `kube-state-metrics`, visualized through a 4-panel Grafana dashboard, and protected by a verified 2-minute high-latency Grafana alert rule.

---

## 16. Commands to Reproduce the Project

```powershell
git clone -b feat/food-ordering-k8s-monitoring https://github.com/UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B.git
cd Utkarsh_Pandey_203_SSED-ESE-Set-B

docker build -t food-ordering-frontend:1.0.0 ./frontend
docker build -t food-ordering-backend:1.0.0 ./backend

minikube start --driver=docker --cpus=2 --memory=3072
minikube image load food-ordering-frontend:1.0.0
minikube image load food-ordering-backend:1.0.0
minikube image load mysql:8.0
minikube image load busybox:1.36
minikube image load prom/prometheus:v2.54.1
minikube image load grafana/grafana:11.2.2
minikube image load registry.k8s.io/kube-state-metrics/kube-state-metrics:v2.13.0

kubectl apply -f k8s/ -f k8s/monitoring/
kubectl get pods -A
```
