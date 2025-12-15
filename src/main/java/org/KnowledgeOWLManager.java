package org;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.RDFXMLDocumentFormat;
import org.semanticweb.owlapi.model.*;
import org.semanticweb.owlapi.vocab.OWL2Datatype;

import java.io.File;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Month;
import java.time.Year;
import java.util.Collection;
import java.util.Objects;
import java.util.Random;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

public final class KnowledgeOWLManager {
    private static final String baseIRI = "http://www.semanticweb.org/forge/ontologies/2025/11/untitled-ontology-2";

    public static final KnowledgeOWLManager INSTANCE = new KnowledgeOWLManager();
    private OWLOntology owlOntology;

    private KnowledgeOWLManager() {
    }

    public void loadOntology(String name) throws Exception {
        try (@NonNull InputStream stream = Objects.requireNonNull(this.getClass().getResourceAsStream("/" + name))) {
            OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
            this.owlOntology = manager.loadOntologyFromOntologyDocument(stream);
            System.out.println("Success: " + this.getOntology().getOntologyID());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public Collection<OWLNamedIndividual> getIndividualsByClass(@NonNull String clazz) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLClass locationClass = df.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + clazz));
        return ontology.individualsInSignature().filter(i -> ontology.classAssertionAxioms(i).anyMatch(a -> a.getClassesInSignature().contains(locationClass))).collect(Collectors.toList());
    }

    public Collection<OWLNamedIndividual> getHistoricalDataForLocation(@NonNull String locationName) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLNamedIndividual location = df.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#" + locationName));
        if (location == null) {
            return Collections.emptyList();
        }
        OWLObjectProperty hasHistorical = df.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ИМЕЕТ"));
        return ontology.objectPropertyAssertionAxioms(location).filter(ax -> ax.getProperty().equals(hasHistorical)).map(ax -> (OWLNamedIndividual) ax.getObject()).collect(Collectors.toList());
    }

    public Collection<OWLNamedIndividual> filterMeasuresForDayAndMonth(@NonNull Collection<OWLNamedIndividual> measures, @NonNull Date targetDate) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLDataProperty dateProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Дата"));

        Calendar calTarget = Calendar.getInstance();
        calTarget.setTime(targetDate);
        int targetDay = calTarget.get(Calendar.DAY_OF_MONTH);
        int targetMonth = calTarget.get(Calendar.MONTH);

        List<OWLNamedIndividual> result = new ArrayList<>();
        AtomicBoolean exactDateExists = new AtomicBoolean(false);

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");

        for (OWLNamedIndividual measure : measures) {
            ontology.dataPropertyAssertionAxioms(measure)
                    .filter(ax -> ax.getProperty().equals(dateProp))
                    .map(ax -> ax.getObject().getLiteral())
                    .forEach(dateStr -> {
                        try {
                            Date d = sdf.parse(dateStr.split("T")[0]);
                            Calendar cal = Calendar.getInstance();
                            cal.setTime(d);
                            int day = cal.get(Calendar.DAY_OF_MONTH);
                            int month = cal.get(Calendar.MONTH);
                            int year = cal.get(Calendar.YEAR);
                            int targetYear = calTarget.get(Calendar.YEAR);

                            if (day == targetDay && month == targetMonth) {
                                if (year < targetYear) {
                                    result.add(measure);
                                } else if (year == targetYear) {
                                    exactDateExists.set(true);
                                    result.add(measure);
                                }
                            }

                        } catch (ParseException e) {
                            e.printStackTrace(System.err);
                        }
                    });
        }

        if (exactDateExists.get()) {
            System.out.println("MEASURES FOR DATE ALREADY EXIST!!");
        }

        return result;
    }

    public Collection<OWLNamedIndividual> getMeasuresForPrevious7Days(@NonNull Collection<OWLNamedIndividual> measures, @NonNull Date targetDate) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLDataProperty dateProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Дата"));

        Calendar calTarget = Calendar.getInstance();
        calTarget.setTime(targetDate);

        Calendar calStart = (Calendar) calTarget.clone();
        calStart.add(Calendar.DAY_OF_YEAR, -7);

        List<OWLNamedIndividual> result = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");

        for (OWLNamedIndividual measure : measures) {
            ontology.dataPropertyAssertionAxioms(measure)
                    .filter(ax -> ax.getProperty().equals(dateProp))
                    .map(ax -> ax.getObject().getLiteral())
                    .forEach(dateStr -> {
                        try {
                            Date d = sdf.parse(dateStr.split("T")[0]);
                            if (!d.before(calStart.getTime()) && d.before(targetDate)) {
                                result.add(measure);
                            }
                        } catch (ParseException e) {
                            e.printStackTrace(System.err);
                        }
                    });
        }

        return result;
    }

    public Collection<OWLNamedIndividual> getMeasurementsForHistoricalData(Collection<OWLNamedIndividual> historicalData) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLObjectProperty containsProp = df.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#СОДЕРЖИТ"));

        return historicalData.stream()
                .flatMap(hist ->
                        ontology.objectPropertyAssertionAxioms(hist).filter(ax -> ax.getProperty().equals(containsProp)).map(ax -> (OWLNamedIndividual) ax.getObject())
                ).collect(Collectors.toList());
    }

    public @NonNull OWLOntology getOntology() {
        return this.owlOntology;
    }

    public List<Weather> convertToWeather(Collection<OWLNamedIndividual> measures) {
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();
        OWLDataFactory df = ontology.getOWLOntologyManager().getOWLDataFactory();
        OWLDataProperty tempProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Температура"));
        OWLDataProperty humProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Влажность"));
        OWLDataProperty windProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#СкоростьВетра"));
        OWLDataProperty pressProp = df.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Давление"));
        OWLObjectProperty hasPhenomenon = df.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ИМЕЕТ_ЯВЛЕНИЕ"));
        OWLObjectProperty describes = df.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ОПИСЫВАЕТ"));
        return measures.stream().map(measure -> {
            OWLNamedIndividual weatherInd = ontology.objectPropertyAssertionAxioms(measure).filter(ax -> ax.getProperty().asOWLObjectProperty().getIRI()
                    .equals(describes.getIRI())).map(ax -> (OWLNamedIndividual) ax.getObject()).findFirst().orElse(null);
            if (weatherInd == null) {
                return new Weather(0, 0, 0, 0, "UNKNOWN");
            }
            double temp = KnowledgeOWLManager.getDataPropertyValue(weatherInd, tempProp, ontology);
            double hum = KnowledgeOWLManager.getDataPropertyValue(weatherInd, humProp, ontology);
            double wind = KnowledgeOWLManager.getDataPropertyValue(weatherInd, windProp, ontology);
            double press = KnowledgeOWLManager.getDataPropertyValue(weatherInd, pressProp, ontology);
            String phenomenon = ontology.objectPropertyAssertionAxioms(weatherInd).filter(ax -> ax.getProperty().asOWLObjectProperty().getIRI()
                    .equals(hasPhenomenon.getIRI())).map(ax -> ((OWLNamedIndividual) ax.getObject()).getIRI().getShortForm()).findFirst().orElse("UNKNOWN");

            System.out.println("+++++++++++++++++++++++");
            System.out.println("Weather for measure: " + measure.getIRI());
            System.out.println("Temperature: " + temp);
            System.out.println("Humidity: " + hum);
            System.out.println("Pressure: " + press);
            System.out.println("WindSpeed: " + wind);
            System.out.println("Phenomenon: " + phenomenon);
            System.out.println("+++++++++++++++++++++++");

            return new Weather(temp, hum, press, wind, phenomenon);
        }).collect(Collectors.toList());
    }

    private static double getDataPropertyValue(OWLNamedIndividual ind, OWLDataProperty prop, OWLOntology ontology) {
        return ontology.dataPropertyAssertionAxioms(ind)
                .filter(ax -> ax.getProperty().equals(prop))
                .map(ax -> {
                    try {
                        return Double.parseDouble(ax.getObject().getLiteral());
                    } catch (NumberFormatException e) {
                        return 0.0;
                    }
                }).findFirst().orElse(0.0);
    }

    public static void generateTestData() throws Exception {
        OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
        OWLDataFactory factory = manager.getOWLDataFactory();

        KnowledgeOWLManager.INSTANCE.loadOntology("weather.owl");
        OWLOntology ontology = KnowledgeOWLManager.INSTANCE.getOntology();

        ontology.individualsInSignature().forEach(individual -> {
            Set<OWLAxiom> axiomsToRemove = ontology.axioms(individual).collect(Collectors.toSet());
            axiomsToRemove.forEach(e -> manager.removeAxiom(ontology, e));
        });

        OWLClass locClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#ЛОКАЦИЯ"));
        OWLClass stationClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#МЕТЕОСТАНЦИЯ"));
        OWLClass histClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#ИСТОРИЧЕСКИЕ_ДАННЫЕ"));
        OWLClass measClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#ИЗМЕРЕНИЕ"));
        OWLClass weatherClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#ПОГОДА"));
        OWLClass forecastClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#КРАТКОСРОЧНЫЙ_ПРОГНОЗ"));
        OWLClass phenomenonClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#ПОГОДНОЕ_ЯВЛЕНИЕ"));
        OWLClass modelClass = factory.getOWLClass(IRI.create(KnowledgeOWLManager.baseIRI + "#МОДЕЛЬ_ПРОГНОЗА"));

        OWLObjectProperty hasHistorical = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ИМЕЕТ"));
        OWLObjectProperty contains = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#СОДЕРЖИТ"));
        OWLObjectProperty describes = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ОПИСЫВАЕТ"));
        OWLObjectProperty hasPhenomenon = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ИМЕЕТ_ЯВЛЕНИЕ"));
        OWLObjectProperty belongsTo = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ПРИНАДЛЕЖИТ"));
        OWLObjectProperty fixes = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ФИКСИРУЕТ"));
        OWLObjectProperty basedOn = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ОСНОВАНА_НА"));
        OWLObjectProperty generates = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ГЕНЕРИРУЕТ"));
        OWLObjectProperty predicts = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ПРЕДСКАЗЫВАЕТ"));
        OWLObjectProperty forLocation = factory.getOWLObjectProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ПРЕДНАЗНАЧЕН_ДЛЯ"));

        OWLDataProperty tempProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Температура"));
        OWLDataProperty humProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Влажность"));
        OWLDataProperty windProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#СкоростьВетра"));
        OWLDataProperty pressProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Давление"));
        OWLDataProperty dateProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#Дата"));
        OWLDataProperty dateForecastProp = factory.getOWLDataProperty(IRI.create(KnowledgeOWLManager.baseIRI + "#ДатаПрогноз"));

        Random rnd = new Random();
        String[] phenomena = {"СОЛНЕЧНО", "ОБЛАЧНО", "ДОЖДЬ", "СНЕГ", "ТУМАН"};

        Map<String, OWLNamedIndividual> phenomenonMap = new HashMap<>();
        for (String phen : phenomena) {
            OWLNamedIndividual phenInd = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#" + phen));
            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(phenomenonClass, phenInd));
            phenomenonMap.put(phen, phenInd);
        }

        for (int locIndex = 1; locIndex <= 2; locIndex++) {
            OWLNamedIndividual loc = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#ЛОКАЦИЯ_" + locIndex));
            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(locClass, loc));

            OWLNamedIndividual station = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#СТАНЦИЯ_ЛОК_" + locIndex));
            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(stationClass, station));
            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(belongsTo, station, loc));

            for (int year = 2019; year <= 2024; year++) {
                for (int month = 1; month <= 12; month++) {
                    int daysInMonth = Month.of(month).length(Year.isLeap(year));
                    for (int day = 1; day <= daysInMonth; day++) {
                        String dayStr = String.format("%02d", day);
                        OWLNamedIndividual hist = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#ЛОК_" + locIndex + "_ИСТОРИЯ_" + year + "-" + month + "-" + dayStr));
                        manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(histClass, hist));
                        manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(hasHistorical, loc, hist));

                        for (int hour = 0; hour < 24; hour++) {
                            String hourStr = String.format("%02d", hour);
                            String isoDate = String.format("%04d-%02d-%02dT%02d:00:00", year, month, day, hour);

                            OWLNamedIndividual meas = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#ЛОК_" + locIndex + "_ИЗМ_" + year + "-" + month + "-" + dayStr + "T" + hourStr + ":00"));
                            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(measClass, meas));
                            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(contains, hist, meas));
                            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(fixes, station, meas));

                            OWLLiteral dateLiteral = factory.getOWLLiteral(isoDate, OWL2Datatype.XSD_DATE_TIME);
                            manager.addAxiom(ontology, factory.getOWLDataPropertyAssertionAxiom(dateProp, meas, dateLiteral));

                            OWLNamedIndividual weather = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#ЛОК_" + locIndex + "_ПОГОДА_" + year + "-" + month + "-" + dayStr + "T" + hourStr + ":00"));
                            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(weatherClass, weather));
                            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(describes, meas, weather));

                            double baseTemp;
                            if (month >= 6 && month <= 8) {
                                baseTemp = 20;
                            } else if (month >= 3 && month <= 5) {
                                baseTemp = 10;
                            } else if (month >= 9 && month <= 11) {
                                baseTemp = 10;
                            } else {
                                baseTemp = 0;
                            }

                            double temp = baseTemp + 5 * Math.sin((Math.PI * hour) / 12) + rnd.nextGaussian() * 2;
                            double hum = 50 + (month >= 6 && month <= 8 ? 20 : 0) - rnd.nextDouble() * 10;
                            double wind = 1 + rnd.nextDouble() * 8;
                            double press = 1000 + rnd.nextGaussian() * 10;

                            String phen;
                            if (temp <= 0) {
                                phen = "СНЕГ";
                            } else if (hum > 80 && temp > 0 && temp < 20) {
                                phen = "ДОЖДЬ";
                            } else if (hum < 50 && temp > 20) {
                                phen = "СОЛНЕЧНО";
                            } else if (hum >= 50 && hum <= 80) {
                                phen = "ОБЛАЧНО";
                            } else {
                                phen = "ТУМАН";
                            }

                            manager.addAxiom(ontology, factory.getOWLDataPropertyAssertionAxiom(tempProp, weather, temp));
                            manager.addAxiom(ontology, factory.getOWLDataPropertyAssertionAxiom(humProp, weather, hum));
                            manager.addAxiom(ontology, factory.getOWLDataPropertyAssertionAxiom(windProp, weather, wind));
                            manager.addAxiom(ontology, factory.getOWLDataPropertyAssertionAxiom(pressProp, weather, press));

                            OWLNamedIndividual phenInd = phenomenonMap.get(phen);
                            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(hasPhenomenon, weather, phenInd));
                        }
                    }
                }
            }

            OWLNamedIndividual model = factory.getOWLNamedIndividual(IRI.create(KnowledgeOWLManager.baseIRI + "#МОДЕЛЬ_ЛОК_" + locIndex));
            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(modelClass, model));
            manager.addAxiom(ontology, factory.getOWLObjectPropertyAssertionAxiom(basedOn, model, loc));
        }

        OWLDocumentFormat format = manager.getOntologyFormat(ontology);
        if (format == null) {
            format = new RDFXMLDocumentFormat();
        }
        manager.saveOntology(ontology, format, IRI.create(new File("generated_full_ontology.owl").toURI()));
        System.out.println("END");
    }
}
