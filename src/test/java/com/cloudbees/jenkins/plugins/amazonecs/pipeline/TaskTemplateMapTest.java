package com.cloudbees.jenkins.plugins.amazonecs.pipeline;

import static org.junit.Assert.assertEquals;

import com.cloudbees.jenkins.plugins.amazonecs.ECSCloud;
import com.cloudbees.jenkins.plugins.amazonecs.ECSTaskTemplate;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

public class TaskTemplateMapTest {

    // Concurrent first adds for a cloud must keep both templates; get() blocks until both threads call it.
    @Test
    public void concurrentFirstAddTemplateKeepsAllTemplates() throws Exception {
        CyclicBarrier bothRead = new CyclicBarrier(2);
        AtomicBoolean adding = new AtomicBoolean(true);
        ConcurrentHashMap<String, List<ECSTaskTemplate>> backing = new ConcurrentHashMap<String, List<ECSTaskTemplate>>() {
            @Override
            public List<ECSTaskTemplate> get(Object key) {
                List<ECSTaskTemplate> value = super.get(key);
                if (adding.get()) {
                    try {
                        bothRead.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (BrokenBarrierException | TimeoutException e) {
                        // Other thread didn't call get(); nothing to wait for.
                    }
                }
                return value;
            }
        };
        TaskTemplateMap map = new TaskTemplateMap(backing);
        ECSCloud cloud = new ECSCloud("mycloud", "mycluster", null);
        ECSTaskTemplate a = template("a");
        ECSTaskTemplate b = template("b");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> fa = pool.submit(() -> map.addTemplate(cloud, a));
            Future<?> fb = pool.submit(() -> map.addTemplate(cloud, b));
            fa.get(10, TimeUnit.SECONDS);
            fb.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        adding.set(false);

        assertEquals(2, map.getTemplates(cloud).size());
    }

    private static ECSTaskTemplate template(String name) {
        return new ECSTaskTemplate(
                name, name, "", "", null, "image", "repositoryCredentials", "launchType",
                "operatingSystemFamily", "cpuArchitecture", false, null, "networkMode",
                "remoteFSRoot", false, null, 0, 0, 0, null, null, null, false, false,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, 0, false);
    }
}
