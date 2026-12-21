# ADR 005 · Batch load through a bucket

**Status:** accepted

## Context
Contracts enter the system through file loads, in small and large scenarios (to measure performance). How the file is received can vary per hierarchy node, and the file can grow large (2 GB in the future).

## Decision
- The file is put in an **S3 bucket** (AWS Emulator). S3 notifies through an **SQS queue**.
- The **key prefix** is the node's path (for example `F1/P1/...`). The **file name mask** tells the layout and treatment.
- The **Integration** service reads the notification, identifies the node by the prefix and the layout by the mask, and **validates the file structure**. If the structure is invalid, it rejects the whole file.
- After validating, the Integration service publishes the lightweight **`FileReceived`** message (Avro) with the load type, bucket, key, size, `etag` and catalogue version. **The content never travels through Kafka** (claim check).
- **Spring Batch** consumes `FileReceived`, takes the effective configuration from the snapshot of **that catalogue version** (ADR 008), pins it for the file and **reads the file from the bucket in chunks**, without loading it whole into memory. Each line becomes events in the contract's stream. Contracts that already exist are treated as duplicates.
- The catalogue version is a **job parameter**, so a restart after a crash uses the same configuration as the first run.
- Load **idempotency** uses `bucket + key + etag`, because the S3 notification is delivered at least once.
- Layouts: **positional/v1** and **positional/v2**, with or without treatment (for example gzip). Treatment happens before the layout is read.
- Each line carries `contract_id`, `fund_id`, `program_id`, `product_id`, `modality_id` and `return_code` (the code that sets how the simulated enablers answer).
- Spring Batch publishes progress to the Redis Stream while reading.
- The **load** is an inheritable node setting, like the flow (ADR 002): the fund sets the default, and any node can override it.

## Consequences
- Kafka never carries file content, only the notice and the link.
- The design already accepts large files, because reading is streamed and the chunk size is configurable.
- A repeated file (same `etag`) is not processed twice.
- The emulator keeps state in memory. For the 2 GB test, memory use must be checked first (backlog SP-02).

## Alternatives considered
- **Sending file content through Kafka:** rejected, because of size and because Kafka is no place for large files.
- **Upload over REST:** rejected, because a file dropped in a bucket is the external integration pattern we want to study.
- **Validating line by line and isolating invalid lines (quarantine):** left for later (backlog DT-01).

## Open
Resume policy when a load fails halfway (backlog DT-05).
