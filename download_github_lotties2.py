import requests

urls = {
    "weather_day.json": "https://raw.githubusercontent.com/Basmilius/weather-icons/master/production/fill/all/clear-day.json",
    "weather_night.json": "https://raw.githubusercontent.com/Basmilius/weather-icons/master/production/fill/all/clear-night.json",
    "weather_rain.json": "https://raw.githubusercontent.com/Basmilius/weather-icons/master/production/fill/all/rain.json",
    "weather_cloud.json": "https://raw.githubusercontent.com/Basmilius/weather-icons/master/production/fill/all/cloudy.json",
    "weather_snow.json": "https://raw.githubusercontent.com/Basmilius/weather-icons/master/production/fill/all/snow.json"
}

for name, url in urls.items():
    print(f"Downloading {name}...")
    resp = requests.get(url)
    if resp.status_code == 200:
        with open(f"app/src/main/res/raw/{name}", "w", encoding="utf-8") as f:
            f.write(resp.text)
    else:
        print(f"Failed: {resp.status_code}")
