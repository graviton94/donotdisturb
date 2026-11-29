"""Run the audited GoogleSQL reports with Google's structured results API."""
from datetime import date
import json
import subprocess
import time
from urllib.error import HTTPError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen


class QueryError(Exception):
    def __init__(self, code, reason):
        super().__init__(f"HTTP {code}")
        self.code = code
        self.reason = reason


class BigQuery:
    def __init__(self, project, location, maximum_bytes):
        self.url = f"https://bigquery.googleapis.com/bigquery/v2/projects/{quote(project, safe='')}"
        self.location = location
        self.maximum_bytes = maximum_bytes
        self.token = subprocess.check_output(["gcloud", "auth", "print-access-token"], text=True).strip()

    def request(self, suffix, body=None):
        data = json.dumps(body).encode() if body is not None else None
        req = Request(self.url + suffix, data=data, headers={
            "Authorization": f"Bearer {self.token}", "Content-Type": "application/json",
        })
        try:
            with urlopen(req, timeout=30) as response:
                return json.load(response)
        except HTTPError as error:
            try:
                errors = json.load(error).get("error", {}).get("errors", [])
                reason = errors[0].get("reason", "") if errors else ""
            except ValueError:
                reason = ""
            raise QueryError(error.code, reason) from None

    def query(self, statement, launch=None):
        body = {
            "query": statement, "useLegacySql": False, "location": self.location,
            "maximumBytesBilled": str(self.maximum_bytes), "timeoutMs": 1_000, "maxResults": 1_000,
        }
        if isinstance(launch, date):
            body["parameterMode"] = "NAMED"
            body["queryParameters"] = [{"name": "launch_day", "parameterType": {"type": "DATE"},
                                       "parameterValue": {"value": launch.isoformat()}}]
        result = self.request("/queries", body)
        deadline = time.monotonic() + 240
        while not result.get("jobComplete"):
            if time.monotonic() > deadline:
                raise TimeoutError("BigQuery query timed out")
            job = result["jobReference"]
            params = urlencode({"location": job.get("location", self.location), "timeoutMs": 5_000, "maxResults": 1_000})
            result = self.request(f"/queries/{quote(job['jobId'], safe='')}?{params}")
        # These queries all select one flat, aggregated table as their final statement.
        fields = result.get("schema", {}).get("fields", [])
        keys = [field["name"] for field in fields]
        rows = result.get("rows", [])
        if result.get("pageToken"):
            raise ValueError("aggregate result exceeded the 1,000 row report limit")
        return [dict(zip(keys, (cell["v"] for cell in row["f"]))) for row in rows]
