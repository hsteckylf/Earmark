package de.danoeh.antennapod.smartplay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.ExecutionException;

public class SmartPlayWorker extends Worker {
    private static final String TAG = "SmartPlayWorker";

    public SmartPlayWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            SmartPlayRepository repository = new SmartPlayRepository(getApplicationContext());
            KeepLatestCleanup.run(getApplicationContext(), repository, new EpisodeHistory(getApplicationContext()));
            regenerate(getApplicationContext(), repository);
            return Result.success();
        } catch (ExecutionException | InterruptedException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            return Result.failure();
        }
    }

    static void regenerate(@NonNull Context context, @NonNull SmartPlayRepository repository)
            throws ExecutionException, InterruptedException {
        SmartPlayList list = repository.getDefaultList();
        if (list == null || !list.isAutoRegenerate() || list.getRules().isEmpty()) {
            Log.d(TAG, "No list to regenerate");
            return;
        }
        SmartPlayGenerator.generate(context, repository, list).get();
        Log.d(TAG, "Queue regenerated");
    }
}
