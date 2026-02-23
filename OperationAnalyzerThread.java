import java.io.*;
import java.nio.file.*;
import java.util.List;

/**
 * Thread 2 of the Multi-Threaded Library Book Tracker.
 * Processes the operation argument (args[1]) using the catalog
 * that was fully loaded by Thread 1 (FileReaderThread).
 * Starts only after Thread 1 has finished completely.
 */
public class OperationAnalyzerThread implements Runnable {

    private final List<Book> catalog;
    private final String operation;
    private final Path filePath;

    /**
     * Constructs an OperationAnalyzerThread.
     *
     * @param catalog   the shared list of books already loaded by Thread 1
     * @param operation the operation argument from args[1]
     * @param filePath  the path to the catalog file, needed for add operations
     */
    public OperationAnalyzerThread(List<Book> catalog, String operation, Path filePath) {
        this.catalog   = catalog;
        this.operation = operation;
        this.filePath  = filePath;
    }

    /**
     * Determines which operation to perform based on the operation argument,
     * then delegates to the appropriate method in LibraryBookTracker.
     * Handles title search, ISBN search, and add book operations.
     * This method is executed when the thread is started via start().
     */
    @Override
    public void run() {
        System.out.println("[Thread 2 - OperationAnalyzer] Starting operation: " + operation);
        try {
            if (LibraryBookTracker.isISBN(operation)) {
                LibraryBookTracker.doISBNSearch(catalog, operation);
            } else if (LibraryBookTracker.isNewRecord(operation)) {
                LibraryBookTracker.doAddBook(catalog, filePath, operation);
            } else {
                LibraryBookTracker.doTitleSearch(catalog, operation);
            }
        } catch (IOException e) {
            System.out.println("[Thread 2 - OperationAnalyzer] Error: " + e.getMessage());
            LibraryBookTracker.errorCount++;
        }
        System.out.println("[Thread 2 - OperationAnalyzer] Finished.");
    }
}
