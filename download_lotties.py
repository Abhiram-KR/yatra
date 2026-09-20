import requests

urls = {
    "weather_rain.json": "https://lottie.host/17d4722d-304b-4f05-be98-fc1d60ba1cd2/D4QjWjG6xX.json",
    "weather_cloud.json": "https://lottie.host/5b244795-bc75-47dc-98df-5edfaed991fb/O1i1pUaYqY.json",
    "weather_snow.json": "https://lottie.host/9e5c54d3-7d7d-4c3d-9d41-e9dbdfa684b3/9K3g2x0t5M.json",
    "weather_day.json": "https://lottie.host/79a8e9bd-6a56-42bc-9d3c-623c93da4c26/A4g9q4L6pS.json",
    "weather_night.json": "https://lottie.host/16e0be4d-a19e-4e4b-9721-3a059fb925f3/s6r7E6H6zQ.json"
}

headers = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8"
}

for name, url in urls.items():
    print(f"Downloading {name}...")
    resp = requests.get(url, headers=headers)
    if resp.status_code == 200:
        with open(f"app/src/main/res/raw/{name}", "w", encoding="utf-8") as f:
            f.write(resp.text)
    else:
        print(f"Failed: {resp.status_code}")
