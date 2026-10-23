package ledger;

import java.util.List;
import picocli.CommandLine.IVersionProvider;

/** {@link IVersionProvider} gives an array, which an Axolotl class cannot return; this adapter takes a list. */
public interface VersionLines extends IVersionProvider {
    List<String> lines() throws Exception;

    @Override
    default String[] getVersion() throws Exception {
        return lines().toArray(String[]::new);
    }
}
