import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

// ---------------------------------------------------------------
// Custom checked exception: thrown when one line of the input file
// cannot be turned into a valid student record.
// ---------------------------------------------------------------
class InvalidRecordException extends Exception {
    public InvalidRecordException(String message) {
        super(message);
    }
}

// ---------------------------------------------------------------
// Student: holds one student's result. Percentage and grade are
// calculated once, when the object is created.
// ---------------------------------------------------------------
class Student {
    public static final double MAX_MARKS_PER_SUBJECT = 100.0;

    private final String name;
    private final double total;
    private final double maxTotal;
    private final double percentage;
    private final String grade;

    public Student(String name, List<Double> marks) {
        this.name = name;

        double sum = 0;
        for (double mark : marks) {
            sum += mark;
        }
        this.total = sum;
        this.maxTotal = marks.size() * MAX_MARKS_PER_SUBJECT;
        this.percentage = (total / maxTotal) * 100;
        this.grade = gradeFor(percentage);
    }

    // Grading scale
    public static String gradeFor(double percentage) {
        if (percentage >= 90) return "A+";
        if (percentage >= 80) return "A";
        if (percentage >= 70) return "B";
        if (percentage >= 60) return "C";
        if (percentage >= 40) return "D";
        return "F";
    }

    public String getName() { return name; }
    public double getTotal() { return total; }
    public double getMaxTotal() { return maxTotal; }
    public double getPercentage() { return percentage; }
    public String getGrade() { return grade; }
    public boolean hasPassed() { return !grade.equals("F"); }
}

// Result of reading the file: the good records and the problems found
class ReadResult {
    final List<Student> students = new ArrayList<>();
    final List<String> problems = new ArrayList<>();
}

// ---------------------------------------------------------------
// Main class
// ---------------------------------------------------------------
public class ReportCardGenerator {

    private static final String NL = System.lineSeparator();

    public static void main(String[] args) {
        // Optional command line arguments: input file, output file
        String inputName = args.length > 0 ? args[0] : "students.txt";
        String outputName = args.length > 1 ? args[1] : "report.txt";

        Path inputPath = Paths.get(inputName);
        Path outputPath = Paths.get(outputName);

        System.out.println("=== Report Card Generator ===");
        System.out.println("Reading from: " + inputPath.toAbsolutePath());

        // ---- Step 1: read the file ----
        ReadResult result;
        try {
            result = readStudents(inputPath);
        } catch (NoSuchFileException e) {
            System.out.println("Error: the file '" + inputName + "' was not found.");
            System.out.println("Check the file name and the folder you are running the program from.");
            offerSampleFile(inputPath);
            return;
        } catch (MalformedInputException e) {
            System.out.println("Error: '" + inputName + "' is not a valid UTF-8 text file.");
            System.out.println("Save it as a plain text (.txt) file and try again.");
            return;
        } catch (IOException e) {
            System.out.println("Error: could not read '" + inputName + "' (" + e.getMessage() + ").");
            return;
        }

        System.out.println("Valid records: " + result.students.size()
                + ", skipped lines: " + result.problems.size());

        if (result.students.isEmpty()) {
            System.out.println("No valid student records were found, so no report was written.");
            for (String problem : result.problems) {
                System.out.println("  " + problem);
            }
            return;
        }

        // ---- Step 2: build the report ----
        String report = buildReport(inputName, result.students, result.problems);

        // ---- Step 3: write the report file ----
        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write(report);
        } catch (IOException e) {
            System.out.println("Error: could not write the report to '" + outputName
                    + "' (" + e.getMessage() + ").");
            return;
        }

        System.out.println();
        System.out.println(report);
        System.out.println("Report saved to: " + outputPath.toAbsolutePath());
    }

    // ---- Reading and validating ----

    // try-with-resources closes the file automatically, even if an error occurs
    private static ReadResult readStudents(Path path) throws IOException {
        ReadResult result = new ReadResult();

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;

                // Some editors add an invisible BOM character at the start of the file
                if (lineNumber == 1 && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }

                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue; // skip blank lines and comments
                }

                try {
                    result.students.add(parseLine(trimmed));
                } catch (InvalidRecordException e) {
                    result.problems.add("Line " + lineNumber + ": " + e.getMessage()
                            + "  [" + trimmed + "]");
                }
            }
        }
        return result;
    }

    // Expected format:  Name,mark1,mark2,mark3,...   (each mark out of 100)
    private static Student parseLine(String line) throws InvalidRecordException {
        String[] parts = line.split(",", -1); // -1 keeps empty fields at the end

        String name = parts[0].trim();
        if (name.isEmpty()) {
            throw new InvalidRecordException("student name is missing");
        }
        if (parts.length < 2) {
            throw new InvalidRecordException("no marks given for " + name);
        }

        List<Double> marks = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            String text = parts[i].trim();

            if (text.isEmpty()) {
                throw new InvalidRecordException("mark #" + i + " is empty");
            }
            // Rejects things Double.parseDouble would quietly accept: "NaN", "Infinity", "85f"
            if (Character.isLetter(text.charAt(text.length() - 1))) {
                throw new InvalidRecordException("mark #" + i + " ('" + text + "') is not a valid number");
            }

            double value;
            try {
                value = Double.parseDouble(text);
            } catch (NumberFormatException e) {
                throw new InvalidRecordException("mark #" + i + " ('" + text + "') is not a valid number");
            }

            if (value < 0 || value > Student.MAX_MARKS_PER_SUBJECT) {
                throw new InvalidRecordException("mark #" + i + " (" + text + ") must be between 0 and "
                        + (int) Student.MAX_MARKS_PER_SUBJECT);
            }
            marks.add(value);
        }
        return new Student(name, marks);
    }

    // ---- Building the report ----

    private static String buildReport(String source, List<Student> students, List<String> problems) {
        // Sort a copy: highest percentage first, ties broken by name
        List<Student> ranked = new ArrayList<>(students);
        ranked.sort(Comparator.comparingDouble(Student::getPercentage).reversed()
                .thenComparing(Student::getName));

        String line = "=".repeat(78);
        StringBuilder sb = new StringBuilder();

        sb.append(line).append(NL);
        sb.append("                      STUDENT REPORT CARD SUMMARY").append(NL);
        sb.append(line).append(NL);
        sb.append("Source file : ").append(source).append(NL);
        sb.append("Generated   : ")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")))
                .append(NL).append(NL);

        sb.append(String.format("%-5s %-22s %8s %8s %12s %-6s %s%n",
                "Rank", "Name", "Total", "Out of", "Percentage", "Grade", "Result"));
        sb.append("-".repeat(78)).append(NL);

        int rank = 0;
        double previousPercentage = -1;
        int position = 0;
        for (Student s : ranked) {
            position++;
            // Students with the same percentage share the same rank
            if (Double.compare(s.getPercentage(), previousPercentage) != 0) {
                rank = position;
                previousPercentage = s.getPercentage();
            }
            sb.append(String.format("%-5d %-22s %8.1f %8.1f %11.2f%% %-6s %s%n",
                    rank,
                    shorten(s.getName(), 22),
                    s.getTotal(),
                    s.getMaxTotal(),
                    s.getPercentage(),
                    s.getGrade(),
                    s.hasPassed() ? "PASS" : "FAIL"));
        }
        sb.append("-".repeat(78)).append(NL).append(NL);

        // Statistics
        double sum = 0;
        int passed = 0;
        Map<String, Integer> distribution = new LinkedHashMap<>();
        for (String g : new String[]{"A+", "A", "B", "C", "D", "F"}) {
            distribution.put(g, 0);
        }
        for (Student s : ranked) {
            sum += s.getPercentage();
            if (s.hasPassed()) passed++;
            distribution.merge(s.getGrade(), 1, Integer::sum);
        }
        Student top = ranked.get(0);
        Student bottom = ranked.get(ranked.size() - 1);

        sb.append("CLASS STATISTICS").append(NL);
        sb.append(String.format("  Students            : %d%n", ranked.size()));
        sb.append(String.format("  Class average       : %.2f%%%n", sum / ranked.size()));
        sb.append(String.format("  Highest             : %s (%.2f%%)%n", top.getName(), top.getPercentage()));
        sb.append(String.format("  Lowest              : %s (%.2f%%)%n", bottom.getName(), bottom.getPercentage()));
        sb.append(String.format("  Passed / Failed     : %d / %d%n", passed, ranked.size() - passed));
        sb.append(NL);

        sb.append("GRADE DISTRIBUTION").append(NL);
        for (Map.Entry<String, Integer> entry : distribution.entrySet()) {
            sb.append(String.format("  %-3s : %d%n", entry.getKey(), entry.getValue()));
        }

        // Problems found in the input file
        if (!problems.isEmpty()) {
            sb.append(NL).append("SKIPPED LINES (").append(problems.size()).append(")").append(NL);
            for (String problem : problems) {
                sb.append("  ").append(problem).append(NL);
            }
        }

        sb.append(line).append(NL);
        return sb.toString();
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 3) + "...";
    }

    // ---- Missing file helper ----

    private static void offerSampleFile(Path path) {
        System.out.print("Create a sample input file at that location? (y/n): ");
        Scanner scanner = new Scanner(System.in);
        if (!scanner.hasNextLine() || !scanner.nextLine().trim().equalsIgnoreCase("y")) {
            return;
        }

        List<String> sample = List.of(
                "# Format: Name,mark1,mark2,mark3,...  (each mark out of 100)",
                "Aarav Sharma,88,92,79,85",
                "Neha Patil,95,91,98,89",
                "Rohan Mehta,45,52,38,60",
                "Sana Khan,abc,80,75,70",
                "Kabir Joshi,72,68,,81",
                "Isha Nair,101,80,90,85",
                "Dev Singh,66,71.5,58,63",
                "Meera Iyer,35,28,41,30",
                "Tara Das"
        );
        try {
            Files.write(path, sample, StandardCharsets.UTF_8);
            System.out.println("Sample file created: " + path.toAbsolutePath());
            System.out.println("Run the program again to generate the report.");
        } catch (IOException e) {
            System.out.println("Could not create the sample file (" + e.getMessage() + ").");
        }
    }
}