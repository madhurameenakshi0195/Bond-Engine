IMAGE := yubi-bond-engine

.PHONY: run price serve test

# One command: build the image and run the end-to-end demo + benchmark on sample data.
run:
	docker build -t $(IMAGE) .
	docker run --rm $(IMAGE)

# Price YOUR OWN bonds from a CSV (same columns as data/sample_bonds.csv):  make price FILE=my_bonds.csv
price:
	docker build -t $(IMAGE) .
	docker run --rm -v "$(abspath $(FILE))":/input/bonds.csv:ro $(IMAGE) java -cp classes com.yubi.bond.Demo /input/bonds.csv --no-bench

# REST API + UI at http://localhost:8080
serve:
	docker build --target serve -t $(IMAGE)-api .
	docker run --rm -p 8080:8080 $(IMAGE)-api

# Full automated suite (unit, edge-case, invariant, property-style, API tests)
test:
	docker run --rm -v "$(CURDIR)":/app -w /app maven:3.9.9-eclipse-temurin-21 mvn -B test
