package org;

import java.util.Date;

public record Forecast(String location, Date forecastDate, Weather weather) {
}