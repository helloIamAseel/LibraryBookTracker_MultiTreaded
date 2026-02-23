import java.io.*;
import java.nio.file.*;
import java.util.List;

/**
 * Thread 1 of the Multi-Threaded Library Book Tracker.
 * Reads the catalog file and populates the shared book list.
 * Must finish completely before Thread 2 (OperationAnalyzerThread) starts.
 */
public class FileReaderThread implements Runnable {

    private final Path filePath;
    private final List<Book> catalog;

    /**
     * Constructs a FileReaderThread.
     *
     * @param filePath the path to the catalog .txt file to read from
     * @param catalog  the shared list that valid Book objects will be added into
     */
    public FileReaderThread(Path filePath, List<Book> catalog) {
        this.filePath = filePath;
        this.catalog  = catalog;
    }

    /**
     * Reads each line from the catalog file, parses it into a Book object,
     * and adds valid books to the shared catalog list.
     * Invalid lines are logged to errors.log and counted as errors.
     * This method is executed when the thread is started via start().
     */
    @Override
    public void run() {
        System.out.println("[Thread 1 - FileReader] Starting to read catalog file...");
        try {
            List<String> rawLines = Files.readAllLines(filePath);
            for (String line : rawLines) {
                if (line.trim().isEmpty()) continue;
                try {
                    Book b = LibraryBookTracker.parseLine(line);
                    catalog.add(b);
                    LibraryBookTracker.validRecords++;
                } catch (BookCatalogException e) {
                    LibraryBookTracker.logError(line, e);
                    LibraryBookTracker.errorCount++;
                }
            }
        } catch (IOException e) {
            System.out.println("[Thread 1 - FileReader] Error reading file: " + e.getMessage());
            LibraryBookTracker.errorCount++;
        }
        System.out.println("[Thread 1 - FileReader] Finished. Valid books loaded: " + catalog.size());
    }
}
