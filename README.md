# SSED ESE Set B (AI316B) — Online Food Ordering System: Docker, Kubernetes, Prometheus & Grafana

**Student Name:** Shivam Rai  
**University Roll Number:** 202401100400177  
**Course:** B.Tech CSE (AIML)  
**Institution:** KIET Group of Institutions  
**Assignment:** SSED ESE Set B (AI316B) — Deployment and Monitoring of an Online Food Ordering System  

---

## 1. Repository & Registry Links

- **Official Starter / Upstream Repository:** https://github.com/atindeRR/SSED-ESE-Set-B
- **Student GitHub Fork:** https://github.com/Shivam2428/SSED-ESE-Set-B
- **GitHub Pull Request (Open):** https://github.com/atindeRR/SSED-ESE-Set-B/pull/52
- **Docker Hub Profile:** https://hub.docker.com/u/rai233225
- **Frontend Image:** `docker.io/rai233225/food-ordering-frontend:v1` (`sha256:9d29e35f8227647a0809027e1510de01d2df8f967f9f9b3734d83632c440cbaf`)
- **Backend Image:** `docker.io/rai233225/food-ordering-backend:v1` (`sha256:251583151458e62a18b221582a8ca355246fb223ad5331fb70cb2228b72cf84b`)

---

## 2. Application Architecture & Technology Stack

- **Frontend:** Angular `18.2.0` (`frontend/`) served via Nginx `1.27-alpine`, proxying `/api/` and `/actuator/` to the Spring Boot backend service (`http://backend:8080`).
- **Backend:** Java `17` + Spring Boot `3.3.5` (`backend/`) with `spring-boot-starter-web`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, `spring-boot-starter-jdbc`, and `mysql-connector-j`.
- **Database:** MySQL `8.0` deployed in Kubernetes with a `1Gi` `PersistentVolumeClaim` (`mysql-pvc`) storing `menu_items` and `orders` tables.
- **Monitoring & Alerting:** Prometheus `v2.54.1` scraping `/actuator/prometheus` every `15s`, paired with Grafana `11.2.2` provisioned with the `Food Ordering Application Performance` dashboard and `Food Ordering High API Latency` alert rule.

### Backend API Endpoints

| Endpoint | Method | Purpose |
|---|---|---|
| `/api/menu` | `GET` | Retrieves menu items from MySQL (`menu_items` table) |
| `/api/orders` | `POST` | Submits and persists a demo order into MySQL (`orders` table) |
| `/api/orders` | `GET` | Lists persisted demo orders from MySQL |
| `/health` & `/api/health` | `GET` | Lightweight health check (`{"status":"ok"}`) used by Kubernetes liveness/readiness probes |
| `/actuator/prometheus` | `GET` | Exposes Micrometer & JVM metrics including `http_server_requests_seconds_bucket` |

---

## 3. Q1 — Docker Containerization

### Dockerfiles
- **Frontend:** Multi-stage build ([frontend/Dockerfile](frontend/Dockerfile)) using `node:20-alpine` to compile `dist/food-ui/browser` and `nginx:1.27-alpine` with [frontend/nginx.conf](frontend/nginx.conf) to serve the SPA and proxy `/api/` and `/actuator/`.
- **Backend:** Multi-stage build ([backend/Dockerfile](backend/Dockerfile)) using `maven:3.9.9-eclipse-temurin-17` and `eclipse-temurin:17-jre-jammy` running as non-root user `appuser`.

### Build, Tag, and Push Commands
```bash
# Build images
docker build -t rai233225/food-ordering-frontend:v1 ./frontend
docker build -t rai233225/food-ordering-backend:v1 ./backend

# Push to Docker Hub (logged in as rai233225)
docker push rai233225/food-ordering-frontend:v1
docker push rai233225/food-ordering-backend:v1
```

---

## 4. Q1 — Kubernetes Deployment (`food-ordering` Namespace)

All resources are deployed into the `food-ordering` namespace (`k8s/`):

| Manifest | Resource(s) | Key Configuration |
|---|---|---|
| [k8s/00-namespace.yaml](k8s/00-namespace.yaml) | `Namespace/food-ordering` | Isolates all Set B workloads |
| [k8s/01-configmap.yaml](k8s/01-configmap.yaml) | `ConfigMap/food-ordering-config` | `MYSQL_DATABASE=food`, `MYSQL_USER=food`, `SPRING_DATASOURCE_URL` via Kubernetes DNS (`mysql.food-ordering.svc.cluster.local:3306/food`), `SERVER_PORT=8080` |
| [k8s/02-secret.yaml](k8s/02-secret.yaml) | `Secret/food-ordering-secret` | `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD` (demo values; never commit real secrets) |
| [k8s/03-database-pvc.yaml](k8s/03-database-pvc.yaml) | `PVC/mysql-pvc` | `1Gi` `ReadWriteOnce` dynamically bound to Minikube `standard` StorageClass |
| [k8s/04-database.yaml](k8s/04-database.yaml) | `Deployment/mysql`, `Service/mysql` | `mysql:8.0`, mounted at `/var/lib/mysql`, `ClusterIP:3306` |
| [k8s/05-backend.yaml](k8s/05-backend.yaml) | `Deployment/backend`, `Service/backend` | CPU/memory requests & limits, HTTP liveness/readiness probes on `/health:8080`, `ClusterIP:8080` |
| [k8s/06-frontend.yaml](k8s/06-frontend.yaml) | `Deployment/frontend`, `Service/frontend` | CPU/memory requests & limits, `NodePort:31080` |
| [k8s/07-ingress.yaml](k8s/07-ingress.yaml) | `Ingress/food-ordering-ingress` | Routes `/` to `frontend:80` |

### Deploy Commands
```bash
# Optional when using local Minikube image cache
minikube image load rai233225/food-ordering-frontend:v1
minikube image load rai233225/food-ordering-backend:v1

kubectl apply -f k8s/
kubectl get all,pvc,cm,secret,ingress -n food-ordering
```

### Local Access URLs (via `kubectl port-forward`)
```bash
kubectl port-forward -n food-ordering svc/frontend 31080:80 --address 127.0.0.1
kubectl port-forward -n food-ordering svc/prometheus 31090:9090 --address 127.0.0.1
kubectl port-forward -n food-ordering svc/grafana 31300:3000 --address 127.0.0.1
```

- **Frontend URL:** `http://localhost:31080` (NodePort `31080`)
- **Backend Health:** `http://localhost:31080/api/health` (and cluster-internal `http://backend.food-ordering.svc.cluster.local:8080/health`)
- **Prometheus URL:** `http://localhost:31090` (NodePort `31090`)
- **Grafana URL:** `http://localhost:31300` (NodePort `31300`, default credentials `admin` / `admin`)

---

## 5. Q2 — Prometheus Monitoring & PromQL Queries

### Spring Boot Actuator & Micrometer Histograms
In [backend/src/main/resources/application.properties](backend/src/main/resources/application.properties):
```properties
management.endpoints.web.exposure.include=health,info,prometheus
management.endpoint.health.probes.enabled=true
management.prometheus.metrics.export.enabled=true
management.metrics.distribution.percentiles-histogram.http.server.requests=true
```

### Prometheus Deployment & Scrape Configuration
Manifests in `prometheus/` ([configmap.yaml](prometheus/configmap.yaml), [deployment.yaml](prometheus/deployment.yaml), [service.yaml](prometheus/service.yaml)) scrape `backend.food-ordering.svc.cluster.local:8080` at `/actuator/prometheus` every `15s`:
```bash
kubectl apply -f prometheus/configmap.yaml -f prometheus/deployment.yaml -f prometheus/service.yaml
```

### Three Required PromQL Queries

1. **HTTP Request Rate (req/s):**
   ```promql
   sum(rate(http_server_requests_seconds_count[5m]))
   ```
   Observed live value during verification: `0.4246` req/s.

2. **95th Percentile HTTP Response Latency (seconds):**
   ```promql
   histogram_quantile(
     0.95,
     sum by (le) (
       rate(http_server_requests_seconds_bucket[5m])
     )
   )
   ```
   Observed live value under normal traffic: `0.486s`; during controlled 1500ms delay test: `1.663s`–`1.756s`.

3. **HTTP 5xx Response Rate (req/s):**
   ```promql
   sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
   ```
   Observed live value: empty result (`0` 5xx errors).

---

## 6. Q2 — Grafana Dashboard & Latency Alerting

### Dashboard Provisioning & Export
- Provisioned via [grafana/datasource.yaml](grafana/datasource.yaml), [grafana/dashboards-configmap.yaml](grafana/dashboards-configmap.yaml), [grafana/deployment.yaml](grafana/deployment.yaml), and [grafana/service.yaml](grafana/service.yaml).
- **Dashboard Export:** [grafana/dashboards/food-ordering-dashboard.json](grafana/dashboards/food-ordering-dashboard.json) (`Food Ordering Application Performance`).
- **Four Panels:**
  1. `HTTP Request Rate` (Time series, `reqps`)
  2. `95th Percentile HTTP Response Latency` (Time series, `s`)
  3. `HTTP 5xx Response Rate` (Time series, `reqps`)
  4. `Backend Pod Availability / Readiness` (Stat panel via `up{job="food-ordering-spring"}`; `kube-state-metrics` was not installed in the cluster, so backend scrape readiness `up` is used instead of fabricating kube-state-metrics pod readiness)

```bash
kubectl apply -f grafana/datasource.yaml -f grafana/dashboards-configmap.yaml -f grafana/deployment.yaml -f grafana/service.yaml
```

### Alert Rule: `Food Ordering High API Latency`
- Exported provisioning definition: [grafana/alerting-rules.yaml](grafana/alerting-rules.yaml)
- **Condition:**
  ```promql
  (histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m]))))
  and
  (sum(rate(http_server_requests_seconds_count[5m])) > 0.05)
  ```
- **Threshold:** `> 1` second
- **Evaluation Interval:** `30s`
- **Pending Period (`for`):** `2m`
- **Minimum Traffic Guard:** `sum(rate(http_server_requests_seconds_count[5m])) > 0.05` combined with `noDataState: OK` and `execErrState: OK` prevents false alerts when there are no incoming requests.
- **Controlled Test Methodology:** Set `APP_SIMULATED_DELAY_MS=1500` on `deployment/backend` (`kubectl set env deployment/backend -n food-ordering APP_SIMULATED_DELAY_MS=1500`), generated periodic requests to `/api/menu`, observed `p95` rise to `1.75s` and alert transition `inactive` → `pending` (`2m`) → `firing`, captured screenshots, and then removed `APP_SIMULATED_DELAY_MS` (`kubectl set env deployment/backend -n food-ordering APP_SIMULATED_DELAY_MS-`) to restore normal operation (`Normal`).

---

## 7. Verification Commands & Evidence

```bash
# Cluster & workload status
kubectl get nodes
kubectl get namespaces
kubectl get all,pvc,cm,secret,ingress -n food-ordering

# Functional API & persistence checks
curl -s http://localhost:31080/api/health
curl -s http://localhost:31080/api/menu
curl -s -X POST -H "Content-Type: application/json" \
  -d '{"items":[{"id":1,"name":"Margherita Pizza","price":249}]}' \
  http://localhost:31080/api/orders
curl -s http://localhost:31080/api/orders
```

All genuine screenshots and command verification logs are saved in [evidence/](evidence/):
- [evidence/q1-docker/](evidence/q1-docker/) — Docker images and Docker Hub manifest digests
- [evidence/q1-kubernetes/](evidence/q1-kubernetes/) — `kubectl` status, PVC `Bound`, probes, limits, events
- [evidence/q1-application/](evidence/q1-application/) — Angular menu & demo order confirmation screenshots + JSON responses
- [evidence/q2-prometheus/](evidence/q2-prometheus/) — Actuator `/actuator/prometheus` sample, Prometheus `UP` target, and 3 PromQL query screenshots
- [evidence/q2-grafana/](evidence/q2-grafana/) — Grafana Prometheus datasource and 4-panel dashboard screenshots
- [evidence/q2-alerting/](evidence/q2-alerting/) — Alert `Firing`, `Normal` recovery, query/threshold, and `2m` pending period screenshots

---

## 8. Troubleshooting Notes

- **Docker Desktop Read-Only BuildKit Error:** Restarting Docker Desktop cleared the stale containerd VM read-only mount before building and pushing images.
- **NodePort Collision with Existing Namespace:** Ports `30080`, `30090`, and `30300` were already allocated by another namespace on the shared Minikube cluster, so Set B services use `31080`, `31090`, and `31300`.
- **Missing Micrometer Histogram Buckets:** Added `management.metrics.distribution.percentiles-histogram.http.server.requests=true` in `application.properties` so `http_server_requests_seconds_bucket` is exported for `histogram_quantile`.
