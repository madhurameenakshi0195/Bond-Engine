IMAGE := yubi-bond-engine

.PHONY: run serve test

# One command: build the image and run the end-to-end demo + benchmark on sample data.
run:
	docker build -t $(IMAGE) .
	docker run --rm $(IMAGE)

# REST API + UI at http://localhost:8080
serve:
	docker build -t $(IMAGE) .
	docker run --rm -p 8080:8080 $(IMAGE) java -jar app.jar

# Full automated suite (unit, edge-case, invariant, property-style, API tests)
test:
	docker run --rm -v "$(CURDIR)":/app -w /app maven:3.9.9-eclipse-temurin-21 mvn -B test
