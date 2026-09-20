import requests

urls = {
    "weather_day.json": "https://raw.githubusercontent.com/zaguiini/lottie-weather/master/animations/01d.json",
    "weather_night.json": "https://raw.githubusercontent.com/zaguiini/lottie-weather/master/animations/01n.json",
    "weather_rain.json": "https://raw.githubusercontent.com/zaguiini/lottie-weather/master/animations/10d.json",
    "weather_cloud.json": "https://raw.githubusercontent.com/zaguiini/lottie-weather/master/animations/04d.json",
    "weather_snow.json": "https://raw.githubusercontent.com/zaguiini/lottie-weather/master/animations/13d.json"
}

for name, url in urls.items():
    print(f"Downloading {name}...")
    resp = requests.get(url)
    if resp.status_code == 200:
        with open(f"app/src/main/res/raw/{name}", "w", encoding="utf-8") as f:
            f.write(resp.text)
    else:
        print(f"Failed: {resp.status_code}")
