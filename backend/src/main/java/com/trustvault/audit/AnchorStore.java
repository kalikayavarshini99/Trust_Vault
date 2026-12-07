package com.trustvault.audit;

import java.io.IOException;
import java.util.List;

/** Write-once storage for chain-head checkpoints, outside the database. */
public interface AnchorStore {

    /** Stores a checkpoint. Existing checkpoints are never overwritten. */
    void write(Checkpoint checkpoint) throws IOException;

    List<Checkpoint> readAll() throws IOException;
}
