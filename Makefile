# Calidad de ms04 en local. Lo mismo corre en GitHub Actions en los PR hacia main
# (.github/workflows/calidad.yml).
#   make calidad       javac -Werror + Checkstyle + PMD + pruebas (PostgreSQL en Testcontainers) + cobertura >= 80 %
#   make lint          solo compilación y linters
#   make integracion   colección Postman contra ms04 y ms06 ya levantados (ver README)

MS04_URL ?= http://localhost:8104
MS06_URL ?= http://localhost:8106

.PHONY: calidad lint pruebas integracion

calidad:
	./mvnw -B verify

lint:
	./mvnw -B compile checkstyle:check pmd:check

pruebas:
	./mvnw -B test

integracion:
	npx -y newman run postman/ms04-ordenes.postman_collection.json -e postman/local.postman_environment.json \
		--env-var baseUrl=$(MS04_URL) --env-var ms06Url=$(MS06_URL)
