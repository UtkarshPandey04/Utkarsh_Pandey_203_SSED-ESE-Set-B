# Online Food Ordering System — Docker, Kubernetes, Prometheus & Grafana (SSED ESE Set B)

> **Submission Links**
> - **Forked Repository:** https://github.com/UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B
> - **Pull Request:** https://github.com/atindeRR/SSED-ESE-Set-B/pull/83
> - **Feature Branch:** `feat/food-ordering-k8s-monitoring`
> - **Full Report:** [REPORT.md](REPORT.md) | [REPORT.pdf](REPORT.pdf)

---

## 1. Project Introduction

This project implements the containerization, Kubernetes deployment, Prometheus instrumentation, Grafana dashboarding, and latency alerting pipeline for the **Online Food Ordering System ("Campus Eats")** as part of the **SSED ESE Set B (AI316B)** assignment.

The baseline starter application was upgraded with real MySQL persistence via Spring JDBC (`menu_items` and `orders` tables), Micrometer HTTP histogram buckets, optimized multi-stage Dockerfiles, complete Kubernetes manifests in `k8s/`, and full cluster monitoring in `k8s/monitoring/`.

---

## 2. Student Information

| Particular | Details |
|---|---|
| **Student Name** | Utkarsh Pandey |
| **Section** | CSEAIML-C |
| **Enrollment Number** | 202401100400203 |
| **Assignment** | SSED ESE Set B |
| **Forked GitHub Repository** | https://github.com/UtkarshPandey04/Utkarsh_Pandey_203_SSED-ESE-Set-B |
| **Pull Request URL** | https://github.com/atindeRR/SSED-ESE-Set-B/pull/83 |

---

## 3. Technology Stack

| Layer | Technology | Version / Image |
|---|---|---|
| **Frontend** | Angular (Standalone SPA) + Nginx | Angular `18.2.x`, `nginx:1.27-alpine` |
| **Backend** | Java + Spring Boot (Web, JDBC, Actuator) | Java `17`, Spring Boot `3.3.5` |
| **Metrics** | Micrometer Prometheus Registry | `micrometer-registry-prometheus` |
| **Database** | MySQL | `mysql:8.0` |
| **Containers** | Docker & Docker Compose | Docker `29.9.3` |
| **Orchestration** | Kubernetes on Minikube | Minikube `v1.39.0` / Kubernetes `v1.37.0` |
| **Monitoring** | Prometheus + `kube-state-metrics` | `prom/prometheus:v2.54.1`, `v2.13.0` |
| **Visualization & Alerting** | Grafana Unified Alerting | `grafana/grafana:11.2.2` |

---

## 4. Repository Structure

```text
.
├── .env.example                          # Sample MySQL environment variables
├── .gitignore
├── docker-compose.yml                    # Local multi-container stack verification
├── README.md                             # Project documentation (this file)
├── REPORT.md                             # Detailed submission report
├── REPORT.pdf                            # Submission-ready PDF report with screenshots
├── backend/
│   ├── .dockerignore
│   ├── Dockerfile                        # Multi-stage Maven build -> Temurin 17 JRE runtime
│   ├── pom.xml
│   └── src/main/
│       ├── java/edu/lab/food/
│       │   ├── FoodApiApplication.java
│       │   └── MenuController.java       # JDBC menu/order persistence, /health, /api/orders
│       └── resources/
│           └── application.properties    # Actuator, Prometheus histograms, MySQL env config
├── frontend/
│   ├── .dockerignore
│   ├── Dockerfile                        # Multi-stage Node 20 build -> Nginx 1.27 runtime
│   ├── angular.json
│   ├── nginx.conf                        # Proxies /api/ and /actuator/ to backend:8080
│   ├── package.json
│   └── src/                              # Angular standalone UI (Campus Eats)
├── k8s/
│   ├── 00-namespace.yaml                 # food-ordering namespace
│   ├── 01-configmap.yaml                 # Non-sensitive DB host, port, and app port
│   ├── 02-secret.yaml                    # Opaque Secret for MySQL demo credentials
│   ├── 03-database-pvc.yaml              # 1Gi ReadWriteOnce PVC for MySQL
│   ├── 04-database.yaml                  # MySQL 8.0 Deployment & ClusterIP Service
│   ├── 05-backend.yaml                   # Backend Deployment, /health probes, limits & ClusterIP
│   ├── 06-frontend.yaml                  # Frontend Deployment, limits & NodePort (30080)
│   ├── 07-ingress.yaml                   # Ingress routing /api and /
│   └── monitoring/
│       ├── 00-kube-state-metrics.yaml    # RBAC + kube-state-metrics in monitoring ns
│       ├── 01-prometheus.yaml            # Prometheus ConfigMap, Deployment & NodePort (30090)
│       └── 02-grafana.yaml               # Grafana datasource provisioning & NodePort (30300)
├── prometheus/
│   ├── prometheus.yml                    # Scrape jobs: food-ordering-spring & kube-state-metrics
│   ├── grafana-dashboard.json            # Exported 4-panel Grafana dashboard
│   └── grafana-alert-rule.json           # Exported p95 latency > 1s for 2m alert rule
└── screenshots/                          # 42 genuine milestone screenshots (01_..08_)
```

---

## 5. System Architecture

```text
[User / Browser]
      │  HTTP (:8088 port-forward / :30080 NodePort)
      ▼
[Frontend Pod — Angular 18 + Nginx]   (namespace: food-ordering)
      │  /api/* & /actuator/* ──► http://backend:8080
      ▼
[Backend Pod — Spring Boot 3.3.5]     (namespace: food-ordering)
      │  JDBC ──► mysql.food-ordering.svc.cluster.local:3306
      ▼
[MySQL 8.0 Pod] ◄──► [PVC: mysql-pvc (1Gi, standard StorageClass)]

[Prometheus Pod]                       (namespace: monitoring)
      ├── Scrapes ──► backend.food-ordering.svc.cluster.local:8080/actuator/prometheus
      └── Scrapes ──► kube-state-metrics.monitoring.svc.cluster.local:8080/metrics
      │
      ▼
[Grafana Pod]                          (namespace: monitoring)
      ├── Datasource: http://prometheus.monitoring.svc.cluster.local:9090
      ├── Dashboard:  Food Ordering Application Performance (4 Panels)
      └── Alert Rule: High 95th Percentile HTTP Latency (> 1s for 2m)
```

---

## 6. Docker Implementation

### Frontend (`frontend/Dockerfile`)
- **Stage 1 (`node:20-alpine`)**: Installs npm packages (`npm install --no-audit --no-fund`) and builds the Angular 18 production bundle (`npm run build`), which outputs static files to `/app/dist/food-ui/browser`.
- **Stage 2 (`nginx:1.27-alpine`)**: Copies [frontend/nginx.conf](frontend/nginx.conf) to `/etc/nginx/conf.d/default.conf` and serves `/usr/share/nginx/html` on port `80`.
- `nginx.conf` forwards `/api/` and `/actuator/` requests to `http://backend:8080/`.

### Backend (`backend/Dockerfile`)
- **Stage 1 (`maven:3.9.9-eclipse-temurin-17-alpine`)**: Resolves dependencies offline (`mvn -B dependency:go-offline`) and builds `food-api-1.0.0.jar` (`mvn -B clean package -DskipTests`).
- **Stage 2 (`eclipse-temurin:17-jre-alpine`)**: Runs the packaged JAR under a non-root user (`appuser`) on port `8080`.

### Build & Verify Locally with Docker Compose
```powershell
docker build -t food-ordering-frontend:1.0.0 ./frontend
docker build -t food-ordering-backend:1.0.0 ./backend
docker compose up -d
docker compose ps
```
- **Frontend UI (Compose):** `http://localhost:8088`
- **Backend API & Health (Compose):** `http://localhost:8080/health`

---

## 7. Docker Image Names and Registry Information

| Service | Image Name & Tag | Size | Usage |
|---|---|---|---|
| **Frontend** | `food-ordering-frontend:1.0.0` | `73.9 MB` | Built locally & loaded into Minikube (`minikube image load`) |
| **Backend** | `food-ordering-backend:1.0.0` | `373 MB` | Built locally & loaded into Minikube (`minikube image load`) |
| **Database** | `mysql:8.0` | `1.1 GB` | Official Docker Hub image loaded into Minikube |

To push to Docker Hub after running `docker login`:
```powershell
docker tag food-ordering-frontend:1.0.0 <dockerhub-username>/food-ordering-frontend:1.0.0
docker tag food-ordering-backend:1.0.0 <dockerhub-username>/food-ordering-backend:1.0.0
docker push <dockerhub-username>/food-ordering-frontend:1.0.0
docker push <dockerhub-username>/food-ordering-backend:1.0.0
```

---

## 8. Kubernetes Architecture

| Resource | Manifest | Key Configuration |
|---|---|---|
| **Namespace** | [00-namespace.yaml](k8s/00-namespace.yaml) | `food-ordering` |
| **ConfigMap** | [01-configmap.yaml](k8s/01-configmap.yaml) | `SERVER_PORT`, `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `SPRING_DATASOURCE_URL` |
| **Secret** | [02-secret.yaml](k8s/02-secret.yaml) | `Opaque` secret with demo `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` |
| **PVC** | [03-database-pvc.yaml](k8s/03-database-pvc.yaml) | `mysql-pvc`, `1Gi`, `ReadWriteOnce` (`standard` StorageClass) |
| **MySQL** | [04-database.yaml](k8s/04-database.yaml) | `mysql:8.0` Deployment (`Recreate`) + ClusterIP `mysql:3306` |
| **Backend** | [05-backend.yaml](k8s/05-backend.yaml) | `wait-for-mysql` initContainer, requests `200m`/`256Mi`, limits `500m`/`512Mi`, `/health` probes, ClusterIP `backend:8080` |
| **Frontend** | [06-frontend.yaml](k8s/06-frontend.yaml) | Requests `50m`/`64Mi`, limits `200m`/`128Mi`, NodePort `30080` |
| **Ingress** | [07-ingress.yaml](k8s/07-ingress.yaml) | Routes `/api` -> `backend:8080` and `/` -> `frontend:80` |

---

## 9. Kubernetes Deployment Instructions

```powershell
# 1. Start Minikube
minikube start --driver=docker --cpus=2 --memory=3072

# 2. Load images into Minikube
minikube image load food-ordering-frontend:1.0.0
minikube image load food-ordering-backend:1.0.0
minikube image load mysql:8.0
minikube image load busybox:1.36
minikube image load prom/prometheus:v2.54.1
minikube image load grafana/grafana:11.2.2
minikube image load registry.k8s.io/kube-state-metrics/kube-state-metrics:v2.13.0

# 3. Apply application & monitoring manifests
kubectl apply -f k8s/ -f k8s/monitoring/

# 4. Verify resources
kubectl get namespaces
kubectl get pods -n food-ordering
kubectl get pods -n monitoring
kubectl get deployments,svc,pvc,cm,secret -n food-ordering

# 5. Access services via port-forward (or Minikube NodePort 30080 / 30090 / 30300)
kubectl port-forward -n food-ordering svc/frontend 8088:80
kubectl port-forward -n food-ordering svc/backend 8080:8080
kubectl port-forward -n monitoring svc/prometheus 9090:9090
kubectl port-forward -n monitoring svc/grafana 3000:3000
```

---

## 10. Environment Variables and Secret Configuration

| Variable | Source | Purpose |
|---|---|---|
| `SERVER_PORT` | `food-ordering-config` ConfigMap | Spring Boot HTTP port (`8080`) |
| `MYSQL_HOST` / `MYSQL_PORT` | `food-ordering-config` ConfigMap | Kubernetes Service DNS (`mysql.food-ordering.svc.cluster.local:3306`) |
| `MYSQL_DATABASE` | `food-ordering-config` ConfigMap | Target MySQL schema (`food`) |
| `SPRING_DATASOURCE_URL` | `food-ordering-config` ConfigMap | JDBC URL connecting backend to MySQL Service DNS |
| `SPRING_DATASOURCE_USERNAME` | `food-ordering-secret` (`MYSQL_USER`) | Database username injected via `secretKeyRef` |
| `SPRING_DATASOURCE_PASSWORD` | `food-ordering-secret` (`MYSQL_PASSWORD`) | Database password injected via `secretKeyRef` |

> **Security note:** Committed manifests use non-sensitive demo placeholders matching [.env.example](.env.example). Replace secret values before any production deployment and never expose secrets in logs or screenshots.

---

## 11. Prometheus Configuration

- **Spring Boot Instrumentation** ([application.properties](backend/src/main/resources/application.properties)):
  - `management.endpoints.web.exposure.include=health,info,prometheus`
  - `management.endpoint.health.probes.enabled=true`
  - `management.prometheus.metrics.export.enabled=true`
  - `management.metrics.distribution.percentiles-histogram.http.server.requests=true` (enables `_bucket` metrics required by `histogram_quantile`)
- **Prometheus Scrape Jobs** ([prometheus/prometheus.yml](prometheus/prometheus.yml)):
  - `food-ordering-spring` -> `backend.food-ordering.svc.cluster.local:8080/actuator/prometheus` (`15s` interval)
  - `kube-state-metrics` -> `kube-state-metrics.monitoring.svc.cluster.local:8080/metrics` (`15s` interval)

---

## 12. PromQL Queries and Explanations

| # | Metric Goal | PromQL Query | Explanation & Observed Result |
|---|---|---|---|
| **1** | HTTP Request Rate | `sum(rate(http_server_requests_seconds_count[5m]))` | Computes total per-second HTTP request rate across all endpoints over a 5m window (observed `~0.37 req/s`). |
| **2** | 95th Percentile Latency | `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))` | Aggregates per-bucket rates by `le` and interpolates p95 latency in seconds (`~0.09s` normal; `1.63s–1.76s` under delay test). |
| **3** | HTTP 5xx Error Rate | `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))` | Measures server error rate per second; returned empty vector (`0` errors) during healthy runs (`or vector(0)` in Grafana). |

---

## 13. Grafana Dashboard Details

- **Datasource:** `Prometheus` (`http://prometheus.monitoring.svc.cluster.local:9090`), provisioned in [02-grafana.yaml](k8s/monitoring/02-grafana.yaml).
- **Dashboard Name:** `Food Ordering Application Performance` (UID: `food-ordering-perf`)
- **Exported JSON:** [prometheus/grafana-dashboard.json](prometheus/grafana-dashboard.json)
- **Panels:**
  1. **HTTP Request Rate Over Time** (Time series, `reqps`)
  2. **95th Percentile HTTP Response Latency** (Time series with `0.5s` warning and `1.0s` critical thresholds, `s`)
  3. **HTTP 5xx Response Rate** (Time series, `reqps`)
  4. **Backend Pod Availability & Readiness** (Stat panel querying `kube_pod_status_ready{namespace="food-ordering", pod=~"backend-.*", condition="true"}` -> `1 / 1 Ready`)

---

## 14. Alerting Configuration

- **Rule Name:** `High 95th Percentile HTTP Latency (> 1s for 2m)` (UID: `food-ordering-p95-latency`)
- **Exported JSON:** [prometheus/grafana-alert-rule.json](prometheus/grafana-alert-rule.json)
- **Evaluation Group & Interval:** `latency-alerts`, evaluated every `10s`, pending period `for: 2m`.
- **Alert Condition:**
  - Query `A`: `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))`
  - Query `B` (minimum-traffic guard): `sum(rate(http_server_requests_seconds_count[5m]))`
  - Expression `C`: `$A > 1 && $B > 0.05` (prevents false alerts when there is no traffic)
- **Controlled Demonstration:** Sent 90 requests to `/api/menu?delayMs=1500` over 2m 42s; verified rule transitioned from `Normal` -> `Pending` (`1.63002s`) -> `Firing` (`1.75974s`).

---

## 15. Application Testing

1. Opened `http://localhost:8088` in browser — **Campus Eats** loaded all 3 menu items from MySQL (`Margherita Pizza` ₹249, `Veg Burger` ₹129, `Pasta Alfredo` ₹199).
2. Clicked **Place demo order** — received `Demo order received — FOOD-1797585419078`.
3. Verified backend REST APIs (`/health`, `/api/menu`, `/api/orders`) and executed MySQL query inside the Pod:
   ```powershell
   kubectl exec -n food-ordering deployment/mysql -- mysql -ufood -pchange-me food -e "SELECT id, order_id, item_names, total_amount, created_at FROM orders;"
   ```
   Confirmed persisted row: `1 | FOOD-1797585419078 | Margherita Pizza | 249`.

---

## 16. Screenshots and Evidence

All **42** genuine screenshots are organized under [screenshots/](screenshots/):

| Milestone Folder | Count | Key Contents |
|---|---|---|
| [01_initial_repository/](screenshots/01_initial_repository/) | 1 | Git fork remote, feature branch, repository tree |
| [02_docker/](screenshots/02_docker/) | 7 | Dockerfiles, multi-stage builds, `docker images`, `docker compose ps`, health & MySQL checks |
| [03_kubernetes/](screenshots/03_kubernetes/) | 7 | Namespaces, pods, deployments, services/endpoints, PVC, ConfigMap/Secret, logs/events |
| [04_application_testing/](screenshots/04_application_testing/) | 4 | Frontend UI menu, submitted demo order, backend API JSON, MySQL pod persistence |
| [05_prometheus/](screenshots/05_prometheus/) | 6 | `/actuator/health`, `/actuator/prometheus`, targets `UP`, PromQL Queries 1–3 |
| [06_grafana/](screenshots/06_grafana/) | 9 | Login, Prometheus datasource, full dashboard, panels 1–4, latency spike, exported JSON |
| [07_alerting/](screenshots/07_alerting/) | 7 | Alert list, edit rule, details, `Pending` state, `Firing` state |
| [08_final_verification/](screenshots/08_final_verification/) | 1 | Final Kubernetes cluster & Git verification |

![Grafana Dashboard](screenshots/06_grafana/03b_grafana_dashboard_latency_spike.png)
![Grafana Alert Firing](screenshots/07_alerting/07_alert_status_firing_view.png)

---

## 17. Troubleshooting

- **`histogram_quantile` returns empty in Prometheus:** Ensure `management.metrics.distribution.percentiles-histogram.http.server.requests=true` is enabled in `application.properties` and send traffic so `_bucket` series exist.
- **Backend fails to connect to MySQL at startup:** Verify `mysql` Pod is Ready and `SPRING_DATASOURCE_URL` resolves `mysql.food-ordering.svc.cluster.local:3306`.
- **Host port `80` conflict during `port-forward`:** Port-forward frontend to `8088:80` or open Minikube NodePort `http://192.168.49.2:30080`.

---

## 18. Cleanup Commands

```powershell
# Remove Kubernetes monitoring and application resources
kubectl delete -f k8s/monitoring/
kubectl delete -f k8s/

# Stop Minikube (optional)
minikube stop

# Stop Docker Compose if running
docker compose down -v
```
