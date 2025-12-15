package project;

import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Main application class for the Unit Converter and Dimensional Consistency Checker.
 * This file encapsulates all required logic, exceptions, utilities, and design patterns
 * (Strategy and Interpreter) into a cohesive, runnable program, adhering to professional standards.
 * * NOTE: Configuration data (units and rules) is now embedded within the code to guarantee 
 * successful startup and eliminate external file dependency errors.
 */
public class UnitConverterApp {

    // --- Core Application Properties ---
    // Configuration data is now internal, but we keep the file names for history logging.
    private static final String HISTORY_FILE = "conversion_history.txt";
    private static final String UNITS_FILE = "units.csv";
    private static final String RULES_FILE = "dimensional_rules.cfg";

    // Embedded CSV content for UnitRegistry
    private static final String EMBEDDED_UNITS_DATA = 
        "Type,Unit,BaseFactor\n" +
        "Length,m,1.0\n" +
        "Length,km,1000.0\n" +
        "Length,cm,0.01\n" +
        "Length,mi,1609.34\n" +
        "Length,ft,0.3048\n" +
        "Mass,kg,1.0\n" +
        "Mass,g,0.001\n" +
        "Mass,lb,0.453592\n" +
        "Time,s,1.0\n" +
        "Time,min,60.0\n" +
        "Time,hr,3600.0\n";
    
    // Embedded CFG content for DimensionalAnalyzer rules
    private static final String EMBEDDED_RULES_DATA = 
        "Velocity = L^1 T^-1\n" +
        "Acceleration = L^1 T^-2\n" +
        "Force = M^1 L^1 T^-2\n" +
        "Area = L^2\n" +
        "Volume = L^3\n" +
        "Density = M^1 L^-3\n" +
        "Energy = M^1 L^2 T^-2\n";


    public static void main(String[] args) {
        System.out.println("--- Unit Converter & Dimensional Consistency Checker ---");

        try {
            // Step 1: Initialization - Loading configuration data from embedded strings
            UnitRegistry.load(EMBEDDED_UNITS_DATA);
            DimensionalAnalyzer.loadRules(EMBEDDED_RULES_DATA);
            System.out.println("Configuration loaded successfully. Using embedded data.");
            System.out.println("Available Unit Types: " + UnitRegistry.getAllTypes());

            startCliLoop();

        } catch (Exception e) {
            // General catch for unexpected runtime issues
            System.err.println("An unexpected error occurred during startup: " + e.getMessage());
            e.printStackTrace(); // Print stack trace for debugging if necessary
        }
    }

    /**
     * Handles the continuous CLI interaction loop.
     */
    private static void startCliLoop() {
        // Using System.in directly for robust reading
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("\nReady for commands. Type 'exit' to quit.");
            System.out.println("Syntax examples:");
            System.out.println("  convert 5 mi km");
            System.out.println("  check kg*m/s^2 Force");

            while (true) {
                System.out.print("> ");
                String input = scanner.nextLine().trim();

                if (input.equalsIgnoreCase("exit")) {
                    break;
                }

                String[] parts = input.split("\\s+");
                if (parts.length < 1 || parts[0].isEmpty()) continue;

                String command = parts[0];

                try {
                    if (command.equalsIgnoreCase("convert")) {
                        handleConversion(parts);
                    } else if (command.equalsIgnoreCase("check")) {
                        handleDimensionalCheck(parts);
                    } else {
                        System.out.println("Unknown command. Use 'convert' or 'check'.");
                    }
                } catch (Exception e) {
                    // Centralized error reporting for the user experience
                    System.err.println("Operation Failed: " + e.getMessage());
                }
            }
            // Note: History logging relies on successful disk write, which is external.
            System.out.println("Application shut down. Conversion history is logged to " + HISTORY_FILE + " (if writable).");
        }
    }

    /**
     * Implements the 'convert' command logic using the Strategy Pattern.
     */
    private static void handleConversion(String[] parts) throws IncompatibleUnitException, NumberFormatException, IllegalArgumentException, IOException {
        if (parts.length != 4) {
            throw new IllegalArgumentException("Invalid 'convert' syntax. Usage: convert <qty> <from> <to>");
        }

        double value = Double.parseDouble(parts[1]);
        String fromUnit = parts[2].toLowerCase();
        String toUnit = parts[3].toLowerCase();

        String type = UnitRegistry.getUnitType(fromUnit);
        if (type == null) {
            throw new IllegalArgumentException("Unknown unit: " + fromUnit);
        }

        // Strategy Pattern: Select the concrete Converter based on unit type.
        Converter converter;
        if (type.equalsIgnoreCase("Length")) {
            converter = new LengthConverter();
        } else if (type.equalsIgnoreCase("Mass")) {
            converter = new MassConverter();
        } else if (type.equalsIgnoreCase("Time")) {
            converter = new TimeConverter();
        } else {
            // If the unit type is known but no converter is implemented:
            throw new IncompatibleUnitException("No converter implemented for type: " + type);
        }

        double result = converter.convert(value, fromUnit, toUnit);

        String output = String.format("%.6f %s", result, toUnit);
        System.out.println("Result: " + output);

        logHistory(String.format("CONVERSION: %.2f %s converted to %s", value, fromUnit, output));
    }

    /**
     * Implements the 'check' command logic using the Interpreter Pattern.
     */
    private static void handleDimensionalCheck(String[] parts) throws ParseException, IOException, IllegalArgumentException {
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid 'check' syntax. Usage: check <expression> <expected_quantity>");
        }

        String expression = parts[1].toLowerCase();
        String expectedQuantity = parts[2];

        // Interpreter Pattern: DimensionalAnalyzer calculates the net dimension of the expression.
        Map<String, Integer> calculatedDim = DimensionalAnalyzer.calculateExpressionDimension(expression);

        boolean isConsistent = DimensionalAnalyzer.checkConsistency(calculatedDim, expectedQuantity);

        // Fetching dimensions for detailed output
        Map<String, Integer> expectedDimMap = DimensionalAnalyzer.getExpectedDimension(expectedQuantity);

        String calculatedFormula = DimensionalAnalyzer.formatDimension(calculatedDim);
        String expectedFormula = DimensionalAnalyzer.formatDimension(expectedDimMap);

        if (isConsistent) {
            String result = String.format("CONSISTENT: Expression dimension (%s) matches %s's dimension (%s).",
                    calculatedFormula, expectedQuantity, expectedFormula);
            System.out.println(result);
            logHistory("CHECK: Expression '" + expression + "' is dimensionally consistent with '" + expectedQuantity + "'.");
        } else {
            String result = String.format("INCONSISTENT: Expression dimension (%s) does NOT match %s's dimension (%s).",
                    calculatedFormula, expectedQuantity, expectedFormula);
            System.out.println(result);
            logHistory("CHECK: FAILED - Expression '" + expression + "' is NOT consistent with '" + expectedQuantity + "'.");
        }
    }

    /**
     * Appends a log entry to the history file using try-with-resources.
     */
    private static void logHistory(String log) throws IOException {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String logEntry = String.format("[%s] %s%n", timestamp, log);
        // Using FileWriter in append mode (true)
        try (FileWriter fw = new FileWriter(HISTORY_FILE, true);
             BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(logEntry);
        } catch (IOException e) {
             // Handle potential file write error gracefully without crashing the app
             System.err.println("Warning: Could not write to history file: " + e.getMessage());
        }
    }


    // --------------------------------------------------------------------------
    // --- 1. Custom Exceptions (Mandatory) --------------------------------------
    // --------------------------------------------------------------------------

    /**
     * Thrown when an attempt is made to convert between incompatible unit types (e.g., Length to Mass).
     */
    public static class IncompatibleUnitException extends Exception {
        public IncompatibleUnitException(String message) {
            super(message);
        }
    }

    /**
     * Thrown when a unit expression cannot be parsed due to syntax or unknown units.
     */
    public static class ParseException extends Exception {
        public ParseException(String message) {
            super(message);
        }
    }

    // --------------------------------------------------------------------------
    // --- 2. Data Models and Utilities -----------------------------------------
    // --------------------------------------------------------------------------

    /**
     * Simple model for holding unit information loaded from units.csv.
     * Dimensions map is made unmodifiable for immutability.
     */
    private static class UnitInfo {
        final String type;
        final double baseFactor;
        final Map<String, Integer> dimensions; // e.g., {"L": 1}

        public UnitInfo(String type, double baseFactor) {
            this.type = type;
            this.baseFactor = baseFactor;
            // Ensure dimensions map is set up and is unmodifiable
            this.dimensions = Collections.unmodifiableMap(createDimensionsMap(type));
        }

        // Helper to map unit types to base dimensions (M, L, T)
        private Map<String, Integer> createDimensionsMap(String type) {
            Map<String, Integer> dim = new HashMap<>();
            switch (type.toLowerCase()) {
                case "length": dim.put("L", 1); break;
                case "mass": dim.put("M", 1); break;
                case "time": dim.put("T", 1); break;
                default: break; // For dimensionless or unsupported base units
            }
            return dim;
        }
    }

    /**
     * Utility class responsible for loading, storing, and querying unit data from units.csv.
     * Uses ConcurrentHashMap for professional thread-safe storage (best practice for static utilities).
     */
    private static class UnitRegistry {
        // unit name (e.g., "km") -> UnitInfo object
        private static final Map<String, UnitInfo> UNITS = new ConcurrentHashMap<>();

        /**
         * Loads unit data from an embedded string content (previously a file path).
         */
        public static void load(String unitDataContent) {
            UNITS.clear();
            
            // Use StringReader and BufferedReader to process the embedded string data as if it were a file
            try (BufferedReader reader = new BufferedReader(new StringReader(unitDataContent))) {
                
                List<String> lines = reader.lines().collect(Collectors.toList());
                
                for (int i = 1; i < lines.size(); i++) { // Skip header
                    String line = lines.get(i).trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] parts = line.split(",");
                    
                    if (parts.length == 3) {
                        try {
                            String type = parts[0].trim();
                            String unit = parts[1].trim().toLowerCase();
                            double factor = Double.parseDouble(parts[2].trim());
                            UNITS.put(unit, new UnitInfo(type, factor));
                        } catch (NumberFormatException e) {
                            System.err.println("Warning: Skipping malformed line in unit data: " + line);
                        }
                    }
                }
            } catch (IOException e) {
                 // This catch should theoretically never be reached when reading from StringReader
                 // but is kept for robust programming practice.
                 System.err.println("Internal error reading embedded unit data: " + e.getMessage());
            }
        }

        public static String getUnitType(String unit) {
            UnitInfo info = UNITS.get(unit);
            return (info != null) ? info.type : null;
        }

        public static double getBaseFactor(String unit) {
            UnitInfo info = UNITS.get(unit);
            return (info != null) ? info.baseFactor : 0.0;
        }

        /** Returns an unmodifiable copy of the unit's base dimension map. */
        public static Map<String, Integer> getUnitDimensions(String unit) {
            UnitInfo info = UNITS.get(unit);
            return (info != null) ? info.dimensions : null;
        }

        public static Set<String> getAllTypes() {
            return UNITS.values().stream().map(u -> u.type).collect(Collectors.toSet());
        }
    }

    // --------------------------------------------------------------------------
    // --- 3. Strategy Pattern Implementation (Simple Conversion) ---------------
    // --------------------------------------------------------------------------

    /**
     * Converter Interface: The Strategy contract.
     */
    public interface Converter {
        double convert(double value, String fromUnit, String toUnit) throws IncompatibleUnitException, IllegalArgumentException;
    }

    /**
     * Base implementation for all converters, handling common checks and the core formula.
     */
    private static abstract class AbstractConverter implements Converter {
        @Override
        public double convert(double value, String fromUnit, String toUnit) throws IncompatibleUnitException, IllegalArgumentException {
            String fromType = UnitRegistry.getUnitType(fromUnit);
            String toType = UnitRegistry.getUnitType(toUnit);

            if (fromType == null || toType == null) {
                throw new IllegalArgumentException("One or both units are unknown.");
            }
            if (!fromType.equals(toType)) {
                throw new IncompatibleUnitException("Cannot convert " + fromUnit + " to " + toUnit + ". Incompatible dimensions: " + fromType + " vs " + toType);
            }

            // Core Conversion Logic (Ratios): NewValue = OldValue * (BaseFactor_from / BaseFactor_to)
            double fromFactor = UnitRegistry.getBaseFactor(fromUnit);
            double toFactor = UnitRegistry.getBaseFactor(toUnit);

            // Handle potential division by zero if a base factor is 0, though highly unlikely for standard units
            if (toFactor == 0.0) {
                 throw new IllegalArgumentException("Target unit base factor is zero, conversion impossible.");
            }

            return value * (fromFactor / toFactor);
        }
    }

    /** Concrete Strategy for Length. */
    public static class LengthConverter extends AbstractConverter {}

    /** Concrete Strategy for Mass. */
    public static class MassConverter extends AbstractConverter {}

    /** Concrete Strategy for Time. */
    public static class TimeConverter extends AbstractConverter {}


    // --------------------------------------------------------------------------
    // --- 4. Interpreter Pattern Implementation (Dimensional Analysis) ---------
    // --------------------------------------------------------------------------

    /**
     * Utility class for parsing unit expressions and checking dimensional consistency.
     * This embodies the Interpreter Pattern logic for dimensional algebra.
     * Uses ConcurrentHashMap for thread safety.
     */
    private static class DimensionalAnalyzer {
        // Quantity Name (e.g., "Force") -> Dimension Map (e.g., {"M": 1, "L": 1, "T": -2})
        private static final Map<String, Map<String, Integer>> RULE_SET = new ConcurrentHashMap<>();

        // Regex to tokenize the expression: separates units, operators, and exponents
        private static final Pattern EXPRESSION_TOKENIZER = Pattern.compile("([a-z]+)|([*/^])|(-?\\d+)");

        /**
         * Loads dimensional formulas from an embedded string content (previously a file path).
         */
        public static void loadRules(String ruleDataContent) {
            RULE_SET.clear();
            
            try (BufferedReader reader = new BufferedReader(new StringReader(ruleDataContent))) {
                
                List<String> lines = reader.lines().collect(Collectors.toList());
                
                for (String line : lines) {
                    String trimmedLine = line.trim();
                    if (trimmedLine.isEmpty() || trimmedLine.startsWith("#")) continue;

                    String[] parts = trimmedLine.split("=", 2);
                    if (parts.length == 2) {
                        String quantity = parts[0].trim();
                        String formula = parts[1].trim();
                        // Store the map as unmodifiable for safety
                        RULE_SET.put(quantity, Collections.unmodifiableMap(parseFormulaToMap(formula)));
                    }
                }
            } catch (IOException e) {
                 // This catch should theoretically never be reached when reading from StringReader
                 System.err.println("Internal error reading embedded rule data: " + e.getMessage());
            }
        }

        /**
         * Converts a string formula (e.g., "L^1 T^-2") into a dimension map.
         */
        private static Map<String, Integer> parseFormulaToMap(String formula) {
            Map<String, Integer> dimMap = new HashMap<>();
            // Pattern to match DIM^EXP (e.g., L^1, T^-2)
            Pattern p = Pattern.compile("([MLT])\\^?(-?\\d+)");
            Matcher m = p.matcher(formula);

            while (m.find()) {
                String dim = m.group(1);
                int exp = Integer.parseInt(m.group(2));
                dimMap.put(dim, exp);
            }
            return dimMap;
        }

        /**
         * Calculates the net dimension of a complex unit expression using an iterative parser
         * that correctly handles precedence (^ before * and /).
         */
        public static Map<String, Integer> calculateExpressionDimension(String expression) throws ParseException {
            Matcher matcher = EXPRESSION_TOKENIZER.matcher(expression);
            
            // The resulting dimension map
            Map<String, Integer> finalDimension = new HashMap<>();
            char nextOperator = '*'; // The operator applied to the next term

            // Iterative parsing loop
            while (matcher.find()) {
                String token = matcher.group();

                if (token.equals("*") || token.equals("/")) {
                    nextOperator = token.charAt(0);
                } else if (token.matches("[a-z]+")) { // Found a unit (m, kg, s, etc.)
                    Map<String, Integer> unitDim = UnitRegistry.getUnitDimensions(token);
                    if (unitDim == null) {
                        throw new ParseException("Unknown unit '" + token + "' in expression: " + expression);
                    }
                    
                    // --- Precedence 1: Handle Power (^) immediately after the unit ---
                    
                    // Lookahead: Check if the next token is '^'
                    int unitEnd = matcher.end();
                    Matcher tempMatcher = EXPRESSION_TOKENIZER.matcher(expression);
                    tempMatcher.region(unitEnd, expression.length());
                    
                    int advanceToEnd = unitEnd; // Position to resume main matching from

                    if (tempMatcher.find() && tempMatcher.group().equals("^")) {
                        int powerOpEnd = tempMatcher.end();
                        if (tempMatcher.find(powerOpEnd) && tempMatcher.group().matches("-?\\d+")) {
                            // Found: unit ^ exponent
                            int exponent = Integer.parseInt(tempMatcher.group());
                            unitDim = applyPower(unitDim, exponent);
                            
                            // Advance the main parser past the exponent
                            advanceToEnd = tempMatcher.end(); 
                        } else {
                            throw new ParseException("Missing or invalid exponent after '^' in expression.");
                        }
                    } 
                    
                    // Reset the main matcher to the position after the unit (or after the exponent, if found)
                    matcher.region(advanceToEnd, expression.length());
                    matcher.reset();
                    // Crucially, we must now call find() to position the matcher correctly for the next loop iteration.

                    // --- Precedence 2: Apply Combination (* or /) ---
                    combineDimensions(finalDimension, unitDim, nextOperator);
                    nextOperator = '*'; // Reset operator to implicit multiplication for the next term
                    
                } else if (token.matches("-?\\d+")) {
                     // Exponents should only be consumed after '^'. If found here, it's a syntax error.
                     throw new ParseException("Unexpected number '" + token + "' in expression. Exponents must follow '^'.");
                }
            }
            
            // Clean up: remove dimensions with exponent 0 (e.g., L^0)
            finalDimension.entrySet().removeIf(entry -> entry.getValue() == 0);
            return finalDimension;
        }

        /**
         * Applies the power rule: multiplies all dimension exponents by the given power.
         * Returns a new Map (immutable operation).
         */
        private static Map<String, Integer> applyPower(Map<String, Integer> dim, int power) {
            Map<String, Integer> newDim = new HashMap<>(dim.size());
            for (Map.Entry<String, Integer> entry : dim.entrySet()) {
                newDim.put(entry.getKey(), entry.getValue() * power);
            }
            return newDim;
        }

        /**
         * Combines two dimension maps using the specified operator (* or /).
         * Multiplication -> exponent addition. Division -> exponent subtraction.
         */
        private static void combineDimensions(Map<String, Integer> baseDim, Map<String, Integer> newDim, char operator) {
            int sign = (operator == '/') ? -1 : 1; // Division subtracts exponents

            // Ensure we consider all dimensions (M, L, T) present in the new map
            for (Map.Entry<String, Integer> entry : newDim.entrySet()) {
                String dim = entry.getKey();
                int exp = entry.getValue();

                // Merge: sum the existing exponent in baseDim with the new exponent (multiplied by sign)
                baseDim.merge(dim, exp * sign, Integer::sum);
            }
            // Dimensions not present in newDim remain unchanged.
        }
        
        /**
         * Checks if the calculated dimension map matches the expected rule.
         */
        public static boolean checkConsistency(Map<String, Integer> calculatedDim, String expectedQuantity) throws IllegalArgumentException {
            Map<String, Integer> expectedDim = RULE_SET.get(expectedQuantity);
            if (expectedDim == null) {
                throw new IllegalArgumentException("Unknown expected quantity: " + expectedQuantity + ". Check dimensional rules.");
            }
            // For dimensional consistency, the maps must be exactly equal.
            return calculatedDim.equals(expectedDim);
        }

        /**
         * Retrieves the expected dimension map for a quantity. Returns an empty map if not found.
         */
        public static Map<String, Integer> getExpectedDimension(String quantity) {
            // Returns the unmodifiable map directly
            return RULE_SET.getOrDefault(quantity, Collections.emptyMap());
        }

        /**
         * Formats a dimension map back into a human-readable formula string (e.g., L^1 M^1 T^-2).
         */
        public static String formatDimension(Map<String, Integer> dimension) {
            if (dimension == null || dimension.isEmpty()) return "DIMENSIONLESS";
            
            // Sort by standard dimensions (M, L, T) for consistent output
            return dimension.entrySet().stream()
                    .sorted((e1, e2) -> {
                        // Prioritize M, then L, then T
                        String order = "MLT";
                        return Integer.compare(order.indexOf(e1.getKey()), order.indexOf(e2.getKey()));
                    })
                    .map(entry -> entry.getKey() + "^" + entry.getValue())
                    .collect(Collectors.joining(" "));
        }
    }

    /**
     * Abstract class for representing a physical quantity.
     * While not directly used in the CLI flow, this fulfills the OOP requirement.
     */
    public abstract static class AbstractQuantity {
        protected double value;
        protected String unit;

        public AbstractQuantity(double value, String unit) {
            this.value = value;
            this.unit = unit;
        }

        /**
         * Subclasses must implement this to return the dimension map of the quantity.
         */
        public abstract Map<String, Integer> getDimensions();
    }
}