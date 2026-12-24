package kg.apc.jmeter.threads;

import kg.apc.jmeter.JMeterPluginsUtils;
import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.gui.util.PowerTableModel;
import org.apache.jmeter.testelement.TestStateListener;
import org.apache.jmeter.testelement.property.CollectionProperty;
import org.apache.jmeter.testelement.property.JMeterProperty;
import org.apache.jmeter.testelement.property.NullProperty;
import org.apache.jmeter.testelement.property.PropertyIterator;
import org.apache.jmeter.threads.JMeterThread;
import org.apache.jmeter.threads.ListenerNotifier;
import org.apache.jorphan.collections.ListedHashTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UltimateThreadGroup extends AbstractSimpleThreadGroup implements TestStateListener {

    private static final Logger log = LoggerFactory.getLogger(UltimateThreadGroup.class);

    public static final String DATA_PROPERTY = "ultimatethreadgroupdata";
    public static final String PROFILE_PROPERTY = "Profile";

    public static final int START_THREADS_CNT_FIELD_NO = 0;
    public static final int INIT_DELAY_FIELD_NO = 1;
    public static final int STARTUP_TIME_FIELD_NO = 2;
    public static final int HOLD_LOAD_FOR_FIELD_NO = 3;
    public static final int SHUTDOWN_TIME_FIELD_NO = 4;

    private PropertyIterator scheduleIT;
    private int threadsToSchedule;
    private JMeterProperty startData;
    private int recordThreads;
    private long delayMs;
    private long startupMs;
    private long holdMs;
    private long shutdownMs;

    @Override
    protected void scheduleThread(JMeterThread thread, long tgStartTime) {
        while (threadsToSchedule < 1) {
            if (!scheduleIT.hasNext()) {
                throw new IllegalStateException("Not enough schedule records for thread #" + thread.getThreadName());
            }
            CollectionProperty record = (CollectionProperty) scheduleIT.next();
            recordThreads = record.get(START_THREADS_CNT_FIELD_NO).getIntValue();
            delayMs = 1000L * record.get(INIT_DELAY_FIELD_NO).getIntValue();
            startupMs = 1000L * record.get(STARTUP_TIME_FIELD_NO).getIntValue();
            holdMs = 1000L * record.get(HOLD_LOAD_FOR_FIELD_NO).getIntValue();
            shutdownMs = 1000L * record.get(SHUTDOWN_TIME_FIELD_NO).getIntValue();
            threadsToSchedule = recordThreads;
        }

        long ascentPoint = tgStartTime + delayMs;
        thread.setStartTime(ascentPoint + startupMs * threadsToSchedule / recordThreads);
        thread.setEndTime(ascentPoint + startupMs + holdMs + shutdownMs * threadsToSchedule / recordThreads);
        thread.setScheduled(true);
        threadsToSchedule--;
    }

    public JMeterProperty getData() {
        JMeterProperty brokenProp = getProperty(PROFILE_PROPERTY);
        JMeterProperty usualProp = getProperty(DATA_PROPERTY);

        if (brokenProp instanceof CollectionProperty) {
            if (usualProp == null || usualProp instanceof NullProperty) {
                log.warn("Copying '{}' into '{}'", PROFILE_PROPERTY, DATA_PROPERTY);
                JMeterProperty newProp = brokenProp.clone();
                newProp.setName(DATA_PROPERTY);
                setProperty(newProp);
            }
            log.warn("Removing property '{}' as invalid", PROFILE_PROPERTY);
            removeProperty(PROFILE_PROPERTY);
        }

        CollectionProperty override = getLoadFromExternalProperty();
        if (override != null) {
            return override;
        }

        return getProperty(DATA_PROPERTY);
    }

    public void setData(CollectionProperty rows) {
        setProperty(rows);
    }

    private CollectionProperty getLoadFromExternalProperty() {
        String profile = getPropertyAsString(PROFILE_PROPERTY);
        if (profile.isEmpty()) {
            return null;
        }
        log.debug("Using threads profile from property {}: {}", PROFILE_PROPERTY, profile);
        PowerTableModel model = new PowerTableModel(UltimateThreadGroupGui.columnIdentifiers,
                UltimateThreadGroupGui.columnClasses);
        addProfileRows(profile, model);
        return model.getRowCount() == 0 ? null
                : JMeterPluginsUtils.tableModelRowsToCollectionProperty(model, DATA_PROPERTY);
    }

    /** Format: spawn(1,1s,1s,1s,1s) spawn(2,1s,3s,1s,2s) */
    static void addProfileRows(String profile, PowerTableModel model) {
        for (String chunk : profile.split("\\)")) {
            try {
                String[] parts = chunk.split("[(,]");
                if (parts.length != 6 || !parts[0].trim().equalsIgnoreCase("spawn")) {
                    throw new IllegalArgumentException("Expected spawn(n,delay,startup,hold,shutdown)");
                }
                Object[] row = new Object[5];
                row[START_THREADS_CNT_FIELD_NO] = String.valueOf(Integer.parseInt(parts[1].trim()));
                for (int i = INIT_DELAY_FIELD_NO; i <= SHUTDOWN_TIME_FIELD_NO; i++) {
                    row[i] = String.valueOf(JMeterPluginsUtils.getSecondsForShortString(parts[i + 1].trim()));
                }
                model.addRow(row);
            } catch (RuntimeException e) {
                log.warn("Wrong chunk ignored: {}", chunk, e);
            }
        }
    }

    @Override
    public int getNumThreads() {
        int result = 0;
        JMeterProperty data = startData != null ? startData : getData();
        if (!(data instanceof NullProperty)) {
            for (JMeterProperty row : (CollectionProperty) data) {
                result += ((CollectionProperty) row).get(START_THREADS_CNT_FIELD_NO).getIntValue();
            }
        }
        return result;
    }

    @Override
    public void start(int groupNum, ListenerNotifier notifier, ListedHashTree tree, StandardJMeterEngine engine) {
        startData = getData();
        try {
            schedule(startData);
            super.start(groupNum, notifier, tree, engine);
        } finally {
            startData = null;
        }
    }

    @Override
    public void testStarted() {
        schedule(getData());
    }

    private void schedule(JMeterProperty data) {
        if (!(data instanceof NullProperty)) {
            scheduleIT = ((CollectionProperty) data).iterator();
        }
        threadsToSchedule = 0;
    }

    @Override
    public void testStarted(String host) {
        testStarted();
    }

    @Override
    public void testEnded() {
    }

    @Override
    public void testEnded(String host) {
        testEnded();
    }
}
