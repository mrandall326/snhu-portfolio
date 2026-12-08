# Benchmark results

Run on November 25, 2026 at 11:29 AM. Each time is the median of 25 runs after a warm-up run.

## Rescue queries on 9,999 records (aac.animals)

| Rescue type | Version | Plan | Returned | Docs examined | Keys examined | Median time (ms) |
|---|---|---|---|---|---|---|
| Water Rescue | A. CS 340 filter, no fitting index | COLLSCAN | 23 | 9,999 | 0 | 3.12 |
| Water Rescue | B. CS 340 filter, new index | IXSCAN rescue_filter | 23 | 200 | 318 | 0.63 |
| Water Rescue | C. Enhanced filter, new index | IXSCAN rescue_filter | 23 | 23 | 30 | 0.30 |
| Mountain or Wilderness Rescue | A. CS 340 filter, no fitting index | COLLSCAN | 18 | 9,999 | 0 | 3.11 |
| Mountain or Wilderness Rescue | B. CS 340 filter, new index | IXSCAN rescue_filter | 18 | 272 | 402 | 0.73 |
| Mountain or Wilderness Rescue | C. Enhanced filter, new index | IXSCAN rescue_filter | 18 | 18 | 33 | 0.30 |
| Disaster or Individual Tracking | A. CS 340 filter, no fitting index | COLLSCAN | 30 | 9,999 | 0 | 3.21 |
| Disaster or Individual Tracking | B. CS 340 filter, new index | IXSCAN rescue_filter | 30 | 389 | 480 | 0.84 |
| Disaster or Individual Tracking | C. Enhanced filter, new index | IXSCAN rescue_filter | 30 | 30 | 42 | 0.35 |

## Loading the unfiltered dashboard

| Approach | Records sent to Python | Median time (ms) |
|---|---|---|
| CS 340: read every record into pandas, count breeds in Python | 9,999 | 50.97 |
| Enhanced: one aggregation pipeline, one page of rows | 10 | 16.89 |

## Rescue queries on 99,990 records (10 copies of the data)

| Rescue type | Version | Plan | Returned | Docs examined | Keys examined | Median time (ms) |
|---|---|---|---|---|---|---|
| Water Rescue | A. CS 340 filter, no fitting index | COLLSCAN | 230 | 99,990 | 0 | 31.72 |
| Water Rescue | B. CS 340 filter, new index | IXSCAN rescue_filter | 230 | 2,000 | 2,118 | 3.98 |
| Water Rescue | C. Enhanced filter, new index | IXSCAN rescue_filter | 230 | 230 | 237 | 1.05 |
| Mountain or Wilderness Rescue | A. CS 340 filter, no fitting index | COLLSCAN | 180 | 99,990 | 0 | 30.26 |
| Mountain or Wilderness Rescue | B. CS 340 filter, new index | IXSCAN rescue_filter | 180 | 2,720 | 2,850 | 4.66 |
| Mountain or Wilderness Rescue | C. Enhanced filter, new index | IXSCAN rescue_filter | 180 | 180 | 195 | 0.91 |
| Disaster or Individual Tracking | A. CS 340 filter, no fitting index | COLLSCAN | 300 | 99,990 | 0 | 31.15 |
| Disaster or Individual Tracking | B. CS 340 filter, new index | IXSCAN rescue_filter | 300 | 3,890 | 3,981 | 6.54 |
| Disaster or Individual Tracking | C. Enhanced filter, new index | IXSCAN rescue_filter | 300 | 300 | 312 | 1.22 |

## Loading the unfiltered dashboard (scaled copy)

| Approach | Records sent to Python | Median time (ms) |
|---|---|---|
| CS 340: read every record into pandas, count breeds in Python | 99,990 | 616.37 |
| Enhanced: one aggregation pipeline, one page of rows | 10 | 240.52 |
