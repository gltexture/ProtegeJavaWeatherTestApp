package org;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.jdesktop.swingx.JXDatePicker;
import org.semanticweb.owlapi.model.OWLNamedIndividual;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.text.DecimalFormat;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.*;
import java.util.stream.Collectors;

public class WeatherForecastUI {
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"DateTime", "Location", "Temp (°C)", "Humidity (%)", "Pressure (hPa)", "Wind (m/s)", "Phenomenon"}, 0
    );
    private final JLabel tempLabel = new JLabel("Temperature: - °C");
    private final JLabel humidityLabel = new JLabel("Humidity: - %");
    private final JLabel pressureLabel = new JLabel("Pressure: - hPa");
    private final JLabel windLabel = new JLabel("Wind Speed: - m/s");
    private final JLabel phenomenonLabel = new JLabel("Phenomenon: -");

    private final AtomicInteger counter = new AtomicInteger();

    public WeatherForecastUI() {
     //try {
     //    KnowledgeOWLManager.generateTestData();
     //} catch (Exception e) {
     //    throw new RuntimeException(e);
     //}
        try {
            KnowledgeOWLManager.INSTANCE.loadOntology("generated_full_ontology.owl");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        this.initUI();
    }

    private String[] getLocations() {
        Collection<OWLNamedIndividual> owlNamedIndividuals = KnowledgeOWLManager.INSTANCE.getIndividualsByClass("#ЛОКАЦИЯ");
        return owlNamedIndividuals.stream().map(e -> e.getIRI().getShortForm()).toArray(String[]::new);
    }

    public Forecast predictWeather(String location, Date targetDate, Collection<Weather> all, Collection<Weather> prev7Days) {
        if (all.isEmpty()) {
            return new Forecast(location, targetDate, new Weather(0, 0, 0, 0, "UNKNOWN"));
        }

        double baseTemp = all.stream().mapToDouble(Weather::temperature).average().orElse(0);
        double baseHum = all.stream().mapToDouble(Weather::humidity).average().orElse(0);
        double basePress = all.stream().mapToDouble(Weather::pressure).average().orElse(0);
        double baseWind = all.stream().mapToDouble(Weather::windSpeed).average().orElse(0);

        double temp = baseTemp;
        double hum = baseHum;
        double press = basePress;
        double wind = baseWind;

        if (!prev7Days.isEmpty()) {
            double[] weights = {1.0, 0.7, 0.5, 0.3, 0.3, 0.3, 0.3};

            double wSum = 0;
            double tSum = 0;
            double hSum = 0;
            double pSum = 0;
            double wWindSum = 0;

            int i = 0;
            for (Weather w : prev7Days) {
                if (i >= weights.length) break;
                double wgt = weights[i++];
                wSum += wgt;

                tSum += w.temperature() * wgt;
                hSum += w.humidity() * wgt;
                pSum += w.pressure() * wgt;
                wWindSum += w.windSpeed() * wgt;
            }

            if (wSum > 0) {
                temp = baseTemp * 0.6 + (tSum / wSum) * 0.4;
                hum = baseHum * 0.6 + (hSum / wSum) * 0.4;
                press = basePress * 0.6 + (pSum / wSum) * 0.4;
                wind = baseWind * 0.6 + (wWindSum / wSum) * 0.4;
            }
        }

        String phenomenon = this.resolvePhenomenon(prev7Days, all);
        Weather predicted = new Weather(this.round(temp), this.round(hum), this.round(press), this.round(wind), phenomenon);

        return new Forecast(location, targetDate, predicted);
    }

    private String resolvePhenomenon(Collection<Weather> prev7Days, Collection<Weather> fallback) {
        List<Weather> last3 = prev7Days.stream().limit(3).toList();

        if (!last3.isEmpty()) {
            double[] weights = {1.0, 0.7, 0.4};

            double hum = 0;
            double press = 0;
            double temp = 0;
            double wind = 0;
            double wSum = 0;

            for (int i = 0; i < last3.size(); i++) {
                Weather w = last3.get(i);
                double k = weights[i];

                hum += w.humidity() * k;
                press += w.pressure() * k;
                temp += w.temperature() * k;
                wind += w.windSpeed() * k;
                wSum += k;
            }

            hum /= wSum;
            press /= wSum;
            temp /= wSum;
            wind /= wSum;

            if (hum > 80 && press < 1005) {
                return "ДОЖДЬ";
            }
            if (hum > 75 && temp <= 0) {
                return "СНЕГ";
            }
            if (wind > 8) {
                return "ОБЛАЧНО";
            }

            return last3.get(0).phenomenon();
        }

        return fallback.stream().collect(Collectors.groupingBy(Weather::phenomenon, Collectors.counting())).entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("UNKNOWN");
    }

    private double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private void prediction(@NonNull DefaultTableModel defaultTableModel, @NonNull String location, @NonNull Date date) {
        System.out.println(location + " " + date);
        final Collection<OWLNamedIndividual> historicalDataForLoc = KnowledgeOWLManager.INSTANCE.getHistoricalDataForLocation(location);
        final Collection<OWLNamedIndividual> weatherMeasures = KnowledgeOWLManager.INSTANCE.getMeasurementsForHistoricalData(historicalDataForLoc);
        final Collection<OWLNamedIndividual> weatherMeasuresFiltered = KnowledgeOWLManager.INSTANCE.filterMeasuresForDayAndMonth(weatherMeasures, date);
        final Collection<OWLNamedIndividual> prev7Days = KnowledgeOWLManager.INSTANCE.getMeasuresForPrevious7Days(weatherMeasures, date);

        if (weatherMeasuresFiltered.isEmpty()) {
            System.out.println("EMPTY");
            return;
        }

        weatherMeasuresFiltered.forEach(e -> {
            System.out.println(e.getIRI().getShortForm());
        });

        System.out.println("PREV 7 DAYS");
        prev7Days.forEach(e -> {
            System.out.println(e.getIRI().getShortForm());
        });

        final Collection<Weather> weathersAll = KnowledgeOWLManager.INSTANCE.convertToWeather(weatherMeasuresFiltered);
        System.out.println("7 DAYS");
        System.out.println();
        System.out.println();
        System.out.println();
        System.out.println();
        final Collection<Weather> weathersPrev7Days = KnowledgeOWLManager.INSTANCE.convertToWeather(weatherMeasuresFiltered);

        Forecast forecast = this.predictWeather(location, date, weathersAll, weathersPrev7Days);

        Weather w = forecast.weather();
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        tableModel.addRow(new Object[]{df.format(forecast.forecastDate()), forecast.location(), w.temperature(), w.humidity(), w.pressure(), w.windSpeed(), w.phenomenon()});
    }

    private void initUI() {
        JFrame frame = new JFrame("Weather Forecast System");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(700, 500);
        frame.setLayout(new BorderLayout());
        frame.setResizable(false);

        JPanel controlPanel = new JPanel(new FlowLayout());
        JLabel locationLabel = new JLabel("Location:");
        JComboBox<String> locationBox = new JComboBox<>(this.getLocations());
        JLabel dateLabel = new JLabel("Forecast DateTime:");
        JXDatePicker datePicker = new JXDatePicker();
        datePicker.setFormats(new SimpleDateFormat("yyyy-MM-dd"));
        JButton forecastButton = new JButton("Predict");

        controlPanel.add(locationLabel);
        controlPanel.add(locationBox);
        controlPanel.add(dateLabel);
        controlPanel.add(datePicker);
        controlPanel.add(forecastButton);

        JPanel resultPanel = new JPanel();
        resultPanel.setLayout(new BoxLayout(resultPanel, BoxLayout.Y_AXIS));
        resultPanel.setBorder(BorderFactory.createTitledBorder("Forecast Result"));

        this.tempLabel.setFont(new Font("Arial", Font.BOLD, 16));
        this.humidityLabel.setFont(new Font("Arial", Font.BOLD, 16));
        this.pressureLabel.setFont(new Font("Arial", Font.BOLD, 16));
        this.windLabel.setFont(new Font("Arial", Font.BOLD, 16));
        this.phenomenonLabel.setFont(new Font("Arial", Font.BOLD, 16));

        resultPanel.add(this.tempLabel);
        resultPanel.add(this.humidityLabel);
        resultPanel.add(this.pressureLabel);
        resultPanel.add(this.windLabel);
        resultPanel.add(this.phenomenonLabel);

        JTable historyTable = new JTable(this.tableModel);
        JScrollPane scrollPane = new JScrollPane(historyTable);
        JPanel historyPanel = new JPanel(new BorderLayout());
        historyPanel.setBorder(BorderFactory.createTitledBorder("Historical Forecasts"));
        historyPanel.add(scrollPane, BorderLayout.CENTER);

        frame.add(controlPanel, BorderLayout.NORTH);
        frame.add(resultPanel, BorderLayout.CENTER);
        frame.add(historyPanel, BorderLayout.SOUTH);
        frame.setVisible(true);

        forecastButton.addActionListener(e -> {
            final String location = (String) locationBox.getSelectedItem();
            final Date dateTime = datePicker.getDate();

            if (location != null && dateTime != null) {
                this.prediction(WeatherForecastUI.this.tableModel, location, dateTime);
            }

            //tableModel.addRow(new Object[]{dateTime, location, df.format(temp), df.format(humidity), df.format(pressure), df.format(wind), phenomenon});
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(WeatherForecastUI::new);
    }
}
