package kg.apc.jmeter.threads;

import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.engine.TreeCloner;
import org.apache.jmeter.threads.AbstractThreadGroup;
import org.apache.jmeter.threads.JMeterContext;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterThread;
import org.apache.jmeter.threads.ListenerNotifier;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.collections.ListedHashTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class AbstractSimpleThreadGroup extends AbstractThreadGroup {
    private static final Logger log = LoggerFactory.getLogger(AbstractSimpleThreadGroup.class);
    private static final long WAIT_TO_DIE = JMeterUtils.getPropDefault("jmeterengine.threadstop.wait", 5 * 1000);
    public static final String THREAD_GROUP_DISTRIBUTED_PREFIX_PROPERTY_NAME = "__jm.D_TG";

    protected final Map<JMeterThread, Thread> allThreads = new ConcurrentHashMap<>();
    private volatile boolean running;

    protected abstract void scheduleThread(JMeterThread thread, long now);

    private static final long TOLERANCE = 1000;
    private long tgStartTime = -1;

    public void scheduleThread(JMeterThread thread) {
        if (System.currentTimeMillis() - tgStartTime > TOLERANCE) {
            tgStartTime = System.currentTimeMillis();
        }
        scheduleThread(thread, tgStartTime);
    }

    @Override
    public void start(int groupNum, ListenerNotifier notifier, ListedHashTree tree, StandardJMeterEngine engine) {
        running = true;
        int numThreads = getNumThreads();
        log.info("Starting thread group number {} threads {}", groupNum, numThreads);

        long now = System.currentTimeMillis();
        JMeterContext context = JMeterContextService.getContext();
        String prefix = JMeterUtils.getPropDefault(THREAD_GROUP_DISTRIBUTED_PREFIX_PROPERTY_NAME, "");
        String namePrefix = (prefix.isEmpty() ? "" : prefix + "-") + getName() + " " + groupNum + "-";

        boolean stopTest = getOnErrorStopTest();
        boolean stopTestNow = getOnErrorStopTestNow();
        boolean stopThread = getOnErrorStopThread();
        boolean nextLoop = getOnErrorStartNextLoop();

        for (int i = 0; running && i < numThreads; i++) {
            JMeterThread jmThread = makeThread(namePrefix + (i + 1), i, notifier, tree, engine, context);
            jmThread.setOnErrorStopTest(stopTest);
            jmThread.setOnErrorStopTestNow(stopTestNow);
            jmThread.setOnErrorStopThread(stopThread);
            jmThread.setOnErrorStartNextLoop(nextLoop);
            scheduleThread(jmThread, now);
            Thread thread = new Thread(jmThread, jmThread.getThreadName());
            allThreads.put(jmThread, thread);
            thread.start();
        }
        log.info("Started thread group number {}", groupNum);
    }

    private JMeterThread makeThread(String name, int threadNum, ListenerNotifier notifier, ListedHashTree tree,
                                    StandardJMeterEngine engine, JMeterContext context) {
        TreeCloner cloner = new TreeCloner(true);
        tree.traverse(cloner);

        JMeterThread thread = new JMeterThread(cloner.getClonedTree(), this, notifier);
        thread.setThreadNum(threadNum);
        thread.setThreadGroup(this);
        thread.setInitialContext(context);
        thread.setThreadName(name);
        thread.setEngine(engine);
        return thread;
    }

    @Override
    public boolean stopThread(String threadName, boolean now) {
        for (Map.Entry<JMeterThread, Thread> entry : allThreads.entrySet()) {
            JMeterThread thread = entry.getKey();
            if (thread.getThreadName().equals(threadName)) {
                thread.stop();
                thread.interrupt();
                if (now) {
                    entry.getValue().interrupt();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public JMeterThread addNewThread(int delay, StandardJMeterEngine engine) {
        return null;
    }

    @Override
    public void threadFinished(JMeterThread thread) {
        log.debug("Ending thread {}", thread.getThreadName());
        allThreads.remove(thread);
    }

    @Override
    public void tellThreadsToStop() {
        running = false;
        allThreads.forEach((jmThread, thread) -> {
            jmThread.stop();
            jmThread.interrupt();
            thread.interrupt();
        });
    }

    @Override
    public void stop() {
        running = false;
        allThreads.keySet().forEach(JMeterThread::stop);
    }

    @Override
    public int numberOfActiveThreads() {
        return allThreads.size();
    }

    @Override
    public boolean verifyThreadsStopped() {
        return allThreads.values().stream().allMatch(this::verifyThreadStopped);
    }

    private boolean verifyThreadStopped(Thread thread) {
        join(thread);
        if (thread.isAlive()) {
            log.warn("Thread won't exit: {}", thread.getName());
            return false;
        }
        return true;
    }

    @Override
    public void waitThreadsStopped() {
        for (Thread thread : allThreads.values()) {
            while (thread.isAlive()) {
                join(thread);
            }
        }
    }

    private void join(Thread thread) {
        try {
            thread.join(WAIT_TO_DIE);
        } catch (InterruptedException e) {
            log.debug("Interrupted", e);
        }
    }
}
