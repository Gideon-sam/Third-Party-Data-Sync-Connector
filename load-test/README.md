# Speed tests of the history page

20 users open the history for 30 seconds, with and without filters. The tests only read: they never
call the partner. Start the app and load the seed data first.

| File | Tool |
|---|---|
| `history.k6.js` | k6. It fails if p95 is over 500 ms |
| `history.jmx` | JMeter. The same test, and it makes a report with charts |

**p95** = 95 of 100 requests were faster than this.

## Run k6

In PowerShell, from the project folder:

```
Get-Content load-test/history.k6.js | docker run --rm -i -e ADMIN_PASSWORD=admin123 grafana/k6:1.8.3 run -
```

## Run JMeter

With [JMeter 5.6.3](https://jmeter.apache.org/download_jmeter.cgi):

```
jmeter -n -t load-test/history.jmx "-Jpassword=admin123" -l results.jtl -e -o report
```

Then open `report/index.html`.

## Our result

Laptop, 100,073 runs in the table, Jan 2, 2027:

| Tool | Requests | Errors | p95 |
|---|---|---|---|
| k6 | 1,123 | 0 | 77 ms |
| JMeter | 1,120 | 0 | 60 ms |
