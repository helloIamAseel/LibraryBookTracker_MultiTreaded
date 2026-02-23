import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * LibraryBookTracker - Multi-Threaded version (Homework 3).
 * Builds on HW2 by splitting file reading and operation processing
 * into two separate threads using the Thread class and Runnable interface.
 *
 * <p>Thread 1 (FileReaderThread) reads and parses the catalog file.
 * Thread 2 (OperationAnalyzerThread) processes the operation argument.
 * Thread 1 must finish completely before Thread 2 starts, enforced by join().</p>
 *
 * <p>Usage: java LibraryBookTracker &lt;catalogFile.txt&gt; &lt;operation&gt;</p>
 */
public class LibraryBookTracker {

    static int validRecords  = 0;
    static int searchResults = 0;
    static int booksAdded    = 0;
    static int errorCount    = 0;

    static Path errorLogPath;

    /**
     * Entry point of the program. Validates arguments, sets up the catalog file,
     * then launches Thread 1 and Thread 2 in sequence using start() and join().
     *
     * @param args args[0] = path to the catalog .txt file,
     *             args[1] = operation (keyword, ISBN, or new record)
     */
    public static void main(String[] args) {

        Runtime.getRuntime().addShutdownHook(new Thread(() ->
            System.out.println("Thank you for using the Library Book Tracker.")));

        try {
            if (args.length < 2) {
                throw new InsufficientArgumentsException(
                    "Need at least 2 arguments: <catalogFile.txt> <operation>");
            }

            String catalogPath = args[0];
            if (!catalogPath.endsWith(".txt")) {
                throw new InvalidFileNameException(
                    "Catalog file must end with .txt, got: " + catalogPath);
            }

            Path filePath = Paths.get(catalogPath);
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
            if (!Files.exists(filePath)) {
                Files.createFile(filePath);
            }

            Path dir = filePath.getParent() != null ? filePath.getParent() : Paths.get(".");
            errorLogPath = dir.resolve("errors.log");

            // Shared catalog list — both threads access this same list
            List<Book> catalog = new ArrayList<>();

            // Thread 1: reads the catalog file and fills the shared list
            Thread fileThread = new Thread(new FileReaderThread(filePath, catalog));

            // Thread 2: processes the operation using the filled catalog
            Thread opThread = new Thread(new OperationAnalyzerThread(catalog, args[1], filePath));

            fileThread.start();   // Start Thread 1
            fileThread.join();    // WAIT — Thread 1 must finish completely before Thread 2 starts

            opThread.start();     // Start Thread 2 (catalog is now fully loaded)
            opThread.join();      // WAIT — Thread 2 must finish before printing statistics

        } catch (InsufficientArgumentsException | InvalidFileNameException e) {
            System.out.println("Error: " + e.getMessage());
            errorCount++;
        } catch (IOException e) {
            System.out.println("File I/O error: " + e.getMessage());
            errorCount++;
        } catch (InterruptedException e) {
            // Thrown by join() if the waiting thread is interrupted
            System.out.println("A thread was interrupted: " + e.getMessage());
            errorCount++;
        }

        System.out.println();
        System.out.println("Valid records processed : " + validRecords);
        System.out.println("Search results          : " + searchResults);
        System.out.println("Books added             : " + booksAdded);
        System.out.println("Errors encountered      : " + errorCount);
    }

    /**
     * Parses a single line from the catalog file into a Book object.
     * The line must follow the format: Title:Author:ISBN:Copies
     *
     * @param line the raw text line from the catalog file
     * @return a valid Book object constructed from the line
     * @throws MalformedBookEntryException if any field is missing, empty, or copies is invalid
     * @throws InvalidISBNException        if the ISBN is not exactly 13 numeric digits
     */
    static Book parseLine(String line) throws BookCatalogException {
        String[] parts = line.split(":", -1);

        if (parts.length != 4) {
            throw new MalformedBookEntryException(
                "Expected 4 fields (Title:Author:ISBN:Copies), got " + parts.length);
        }

        String title     = parts[0].trim();
        String author    = parts[1].trim();
        String isbn      = parts[2].trim();
        String copiesStr = parts[3].trim();

        if (title.isEmpty())  throw new MalformedBookEntryException("Title is empty");
        if (author.isEmpty()) throw new MalformedBookEntryException("Author is empty");

        if (!isbn.matches("\\d{13}")) {
            throw new InvalidISBNException(
                "ISBN must be exactly 13 digits, got: '" + isbn + "'");
        }

        int copies;
        try {
            copies = Integer.parseInt(copiesStr);
        } catch (NumberFormatException e) {
            throw new MalformedBookEntryException("Copies is not an integer: '" + copiesStr + "'");
        }
        if (copies <= 0) {
            throw new MalformedBookEntryException("Copies must be > 0, got: " + copies);
        }

        return new Book(title, author, isbn, copies);
    }

    /**
     * Checks whether the given argument is a 13-digit ISBN.
     *
     * @param arg the operation argument from the command line
     * @return true if the argument is exactly 13 digits, false otherwise
     */
    static boolean isISBN(String arg) {
        return arg.matches("\\d{13}");
    }

    /**
     * Checks whether the given argument is a new book record.
     * A new record contains exactly 3 colons (title:author:isbn:copies).
     *
     * @param arg the operation argument from the command line
     * @return true if the argument contains exactly 3 colons, false otherwise
     */
    static boolean isNewRecord(String arg) {
        long colons = arg.chars().filter(c -> c == ':').count();
        return colons == 3;
    }

    /**
     * Searches the catalog for books whose title contains the given keyword
     * (case-insensitive) and prints all matches in aligned columns.
     * Logs an error if no matches are found.
     *
     * @param catalog the list of books loaded from the catalog file
     * @param keyword the title keyword to search for
     */
    static void doTitleSearch(List<Book> catalog, String keyword) {
        String lowerKey = keyword.toLowerCase();
        List<Book> matches = new ArrayList<>();
        for (Book b : catalog) {
            if (b.getTitle().toLowerCase().contains(lowerKey)) {
                matches.add(b);
            }
        }

        if (matches.isEmpty()) {
            System.out.println("No books found matching title keyword: " + keyword);
            MalformedBookEntryException e = new MalformedBookEntryException(
                "No results for title keyword: " + keyword);
            logError(keyword, e);
            errorCount++;
        } else {
            printHeader();
            for (Book b : matches) {
                printBook(b);
                searchResults++;
            }
        }
    }

    /**
     * Searches the catalog for a book with an ISBN exactly matching the given value.
     * Prints the result if exactly one match is found.
     *
     * @param catalog the list of books loaded from the catalog file
     * @param isbn    the 13-digit ISBN to search for
     */
    static void doISBNSearch(List<Book> catalog, String isbn) {
        List<Book> matches = new ArrayList<>();
        for (Book b : catalog) {
            if (b.getIsbn().equals(isbn)) {
                matches.add(b);
            }
        }

        try {
            if (matches.size() > 1) {
                throw new DuplicateISBNException(
                    "More than one book found with ISBN: " + isbn);
            }
            if (matches.isEmpty()) {
                System.out.println("No book found with ISBN: " + isbn);
            } else {
                printHeader();
                printBook(matches.get(0));
                searchResults++;
            }
        } catch (DuplicateISBNException e) {
            System.out.println("Error: " + e.getMessage());
            logError(isbn, e);
            errorCount++;
        }
    }

    /**
     * Parses, validates, and adds a new book to the catalog file.
     * Keeps the catalog sorted alphabetically by title after insertion.
     *
     * @param catalog  the current list of books in memory
     * @param filePath the path to the catalog file to write the updated list to
     * @param record   the new book record string in Title:Author:ISBN:Copies format
     * @throws IOException if the catalog file cannot be written to
     */
    static void doAddBook(List<Book> catalog, Path filePath, String record) throws IOException {
        try {
            Book newBook = parseLine(record);
            catalog.add(newBook);
            catalog.sort(Comparator.comparing(b -> b.getTitle().toLowerCase()));

            List<String> lines = new ArrayList<>();
            for (Book b : catalog) lines.add(b.toFileString());
            Files.write(filePath, lines);

            System.out.println("Book added successfully:");
            printHeader();
            printBook(newBook);
            booksAdded++;

        } catch (BookCatalogException e) {
            System.out.println("Error adding book: " + e.getMessage());
            logError(record, e);
            errorCount++;
        }
    }

    /**
     * Prints the table header row with column names in aligned format.
     */
    static void printHeader() {
        System.out.printf("%-30s %-20s %-15s %5s%n", "Title", "Author", "ISBN", "Copies");
        System.out.println("-".repeat(72));
    }

    /**
     * Prints a single book's details in aligned columns.
     *
     * @param b the Book object to print
     */
    static void printBook(Book b) {
        System.out.printf("%-30s %-20s %-15s %5d%n",
            b.getTitle(), b.getAuthor(), b.getIsbn(), b.getCopies());
    }

    /**
     * Appends one error entry to the errors.log file located in the
     * same directory as the catalog file.
     *
     * @param offendingText the text that caused the error (bad catalog line or bad argument)
     * @param e             the exception that was thrown, used for its class name and message
     */
    static void logError(String offendingText, Exception e) {
        if (errorLogPath == null) return;

        String timestamp = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        String logLine = String.format("[%s] INVALID INPUT: \"%s\" - %s: %s%n",
            timestamp, offendingText, e.getClass().getSimpleName(), e.getMessage());

        try (FileWriter fw = new FileWriter(errorLogPath.toFile(), true)) {
            fw.write(logLine);
        } catch (IOException ioEx) {
            System.out.println("Warning: could not write to error log: " + ioEx.getMessage());
        }
    }
}
