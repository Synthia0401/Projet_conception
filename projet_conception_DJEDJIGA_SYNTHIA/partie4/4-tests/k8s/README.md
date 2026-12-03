# Kubernetes (partie 6)

À faire :
- un `Deployment` + `Service` pour `monitor-service` et `supervisor-service` ;
- un `StatefulSet` pour les philosophes (identité stable : `philo-0`, `philo-1`... → le `PHILO_ID`
  peut se déduire du nom du pod) + un `Service` headless pour qu'ils se joignent entre eux ;
- `livenessProbe` / `readinessProbe` sur `/actuator/health` ;
- ZooKeeper et Kafka (manifests ou chart Helm).
