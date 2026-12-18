# SSED ESE Set B (AI316B) — Online Food Ordering System: Docker, Kubernetes & Monitoring

**Student Name:** Shivam Rai  
**University Roll Number:** 202401100400177  
**Course:** B.Tech CSE (AIML)  
**Institution:** KIET Group of Institutions  
**Assignment:** SSED ESE Set B — AI316B  
**GitHub Fork:** https://github.com/Shivam2428/SSED-ESE-Set-B  
**Upstream Repository:** https://github.com/atindeRR/SSED-ESE-Set-B  
**Pull Request URL:** https://github.com/atindeRR/SSED-ESE-Set-B/pull/52  
**Docker Hub:** https://hub.docker.com/u/rai233225  

---

## 1. Project Overview & Architecture

This repository implements the containerization, Kubernetes deployment, and full-stack observability (Prometheus + Grafana + Alerting) for the **Online Food Ordering System ("Campus Eats")**.

### Application Architecture
```
[Browser / User]
       │  (HTTP :30080 / Ingress)
       ▼
[Angular 18 Frontend (Nginx)]  ─── /api/* ──▶  [Spring Boot 3.3.5 Backend :8080]
                                                       │                ▲
                                              (JDBC :3306)     (/actuator/prometheus)
                                                       ▼                │
                                                [MySQL 8.0 + PVC]  [Prometheus :30090]
                                                                        ▲
                                                                   [Grafana :30300]
                                                                   (Dashboard + Alert)
```

### Technology Stack
- **Frontend:** Angular 18 (`@angular/cli` 18.2), Nginx 1.27 Alpine
- **Backend:** Java 17, Spring Boot 3.3.5, Spring JDBC, Spring Boot Actuator, Micrometer Prometheus Registry
- **Database:** MySQL 8.0 with `1Gi` PersistentVolumeClaim (`standard` StorageClass)
- **Containerization:** Multi-stage Dockerfiles (`node:20-alpine` → `nginx:1.27-alpine`, `maven:3.9.9-eclipse-temurin-17-alpine` → `eclipse-temurin:17-jre-alpine`)
- **Orchestration:** Kubernetes (Minikube v1.39.0 / Kubernetes v1.37.0)
- **Monitoring & Alerting:** Prometheus v2.55.1, `kube-state-metrics` v2.13.0, Grafana 11.3.0

---

## 2. Q1 — Docker Containerization

### Docker Images
- **Frontend:** `rai233225/food-ordering-frontend:v1` (`73.9MB`)
- **Backend:** `rai233225/food-ordering-backend:v1` (`373MB`)

### Build & Push Commands
```bash
# Build images
docker build -t rai233225/food-ordering-frontend:v1 ./frontend
docker build -t rai233225/food-ordering-backend:v1 ./backend

# Push to Docker Hub
docker login
docker push rai233225/food-ordering-frontend:v1
docker push rai233225/food-ordering-backend:v1
```

---

## 3. Q1 — Kubernetes Deployment

All application resources are deployed inside the `food-ordering` namespace (`k8s/`):

| Manifest | Resource | Purpose |
|---|---|---|
| `k8s/00-namespace.yaml` | Namespace `food-ordering` | Isolates application workloads |
| `k8s/01-configmap.yaml` | ConfigMap `food-config` | Non-sensitive DB host, port, DB name, `SPRING_DATASOURCE_URL` |
| `k8s/02-secret.yaml` | Secret `mysql-secret` | MySQL and Spring Boot datasource credentials |
| `k8s/03-database-pvc.yaml` | PVC `mysql-pvc` | `1Gi` `ReadWriteOnce` persistent volume (`standard` StorageClass) |
| `k8s/04-database.yaml` | Deployment & ClusterIP Service `mysql` | MySQL 8.0 database on port `3306` |
| `k8s/05-backend.yaml` | Deployment & ClusterIP Service `backend` | Spring Boot API on port `8080` with `/health` liveness & readiness probes and CPU/memory limits |
| `k8s/06-frontend.yaml` | Deployment & NodePort Service `frontend` | Angular + Nginx UI on port `80` (NodePort `30080`) |
| `k8s/07-ingress.yaml` | Ingress `food-ordering-ingress` | HTTP routing for `/` -> `frontend:80` |

### Deploy Commands
```bash
kubectl apply -f k8s/
kubectl get pods,svc,pvc -n food-ordering
```

### Local Access (Port-Forward)
```bash
kubectl port-forward svc/frontend 30080:80 -n food-ordering
kubectl port-forward svc/backend 8080:8080 -n food-ordering
```
- **Frontend URL:** `http://127.0.0.1:30080/`
- **Backend API Endpoints:**
  - `GET /health` -> `{"status":"ok"}`
  - `GET /api/menu` -> JSON array of menu items
  - `POST /api/orders` -> Persists order in MySQL and returns order confirmation
  - `GET /api/orders` -> Lists persisted orders from MySQL
  - `GET /actuator/prometheus` -> Prometheus metrics endpoint

---

## 4. Q2 — Prometheus Monitoring, Grafana Dashboard & Alerting

Monitoring components are deployed in the `monitoring` namespace (`prometheus/` and `grafana/`):
- **Prometheus:** `http://127.0.0.1:30090` (`kubectl port-forward svc/prometheus 9090:9090 -n monitoring`)
- **Grafana:** `http://127.0.0.1:3000` (`kubectl port-forward svc/grafana 3000:3000 -n monitoring`, credentials `admin` / `admin`)

### Prometheus Scrape Configuration (`prometheus/prometheus.yml`)
- `food-ordering-spring`: scrapes `backend.food-ordering.svc.cluster.local:8080` at `/actuator/prometheus` every `15s`.
- `kube-state-metrics`: scrapes `kube-state-metrics.monitoring.svc.cluster.local:8080` for Pod readiness metrics.

### Required PromQL Queries
1. **HTTP Request Rate:**
   ```promql
   sum(rate(http_server_requests_seconds_count[5m]))
   ```
2. **95th Percentile HTTP Response Latency:**
   ```promql
   histogram_quantile(
     0.95,
     sum by (le) (
       rate(http_server_requests_seconds_bucket[5m])
     )
   )
   ```
3. **HTTP 5xx Response Rate:**
   ```promql
   sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
   ```

### Grafana Dashboard & Alert
- **Dashboard Export:** `grafana/dashboards/food-ordering-dashboard.json` (**Food Ordering Application Performance**)
  - Panel 1: HTTP Request Rate (Time series)
  - Panel 2: 95th Percentile HTTP Response Latency (Time series)
  - Panel 3: HTTP 5xx Response Rate (Time series)
  - Panel 4: Backend Pod Availability / Readiness (`kube_pod_status_ready`)
- **Alert Rule (`grafana/alerting.yaml`):** **Food Ordering High API Latency**
  - Condition: `p95 latency > 1s` AND `request rate > 0.01 req/s` (minimum-traffic guard to prevent false alerts on idle traffic)
  - Evaluation interval: `30s`
  - Pending period (`for`): `2m`

---

## 5. Verification & Evidence

All screenshots and command outputs are stored in `evidence/`:
- `evidence/q1-docker/docker-images.txt`
- `evidence/q1-kubernetes/cluster-info.txt`, `food-ordering-resources.txt`, `monitoring-resources.txt`
- `evidence/q1-application/frontend-campus-eats-order.png`
- `evidence/q2-prometheus/prometheus-targets-up.png`, `promql-request-rate-table.png`, `promql-request-rate-graph.png`
- `evidence/q2-grafana/grafana-dashboard-performance.png`
- `evidence/q2-alerting/grafana-alert-rule.png`

---

## 6. Troubleshooting Notes
- Added `management.metrics.distribution.percentiles-histogram.http.server.requests=true` to `backend/src/main/resources/application.properties` so Micrometer exposes `http_server_requests_seconds_bucket` histograms required by `histogram_quantile`.
- Added `allowPublicKeyRetrieval=true` to `SPRING_DATASOURCE_URL` in `k8s/01-configmap.yaml` for MySQL 8.0 JDBC connectivity.
