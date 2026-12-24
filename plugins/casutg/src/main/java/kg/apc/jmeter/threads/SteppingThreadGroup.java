package kg.apc.jmeter.threads;

import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.threads.JMeterThread;
import org.apache.jmeter.threads.ListenerNotifier;
import org.apache.jorphan.collections.ListedHashTree;

public class SteppingThreadGroup extends AbstractSimpleThreadGroup {

    private static final String THREAD_GROUP_DELAY = "Threads initial delay";
    private static final String INC_USER_PERIOD = "Start users period";
    private static final String INC_USER_COUNT = "Start users count";
    private static final String INC_USER_COUNT_BURST = "Start users count burst";
    private static final String DEC_USER_PERIOD = "Stop users period";
    private static final String DEC_USER_COUNT = "Stop users count";
    private static final String FLIGHT_TIME = "flighttime";
    private static final String RAMPUP = "rampUp";

    private Plan plan;

    @Override
    public void start(int groupNum, ListenerNotifier notifier, ListedHashTree tree, StandardJMeterEngine engine) {
        plan = new Plan();
        try {
            super.start(groupNum, notifier, tree, engine);
        } finally {
            plan = null;
        }
    }

    @Override
    protected void scheduleThread(JMeterThread thread, long tgStartTime) {
        Plan p = plan != null ? plan : new Plan();
        int threadNum = thread.getThreadNum();
        boolean inBurst = threadNum < p.burst;
        int bucket = inBurst ? 0 : 1 + (threadNum - p.burst) / p.inCount;
        int bucketSize = inBurst ? p.burst : p.inCount;
        int position = inBurst ? threadNum : (threadNum - p.burst) % p.inCount;

        thread.setStartTime(tgStartTime + p.delay + bucket * p.iteration + position * (p.rampUp / bucketSize));
        thread.setEndTime(tgStartTime + p.descentOffset + p.outPeriod * (threadNum / p.outCount));
        thread.setScheduled(true);
    }

    private final class Plan {
        final int inCount;
        final int outCount;
        final int burst;
        final long rampUp = 1000L * getRampUpAsInt();
        final long iteration = 1000L * getInUserPeriodAsInt() + rampUp;
        final long delay = 1000L * getThreadGroupDelayAsInt();
        final long outPeriod = 1000L * getOutUserPeriodAsInt();
        final long descentOffset;

        Plan() {
            int numThreads = getNumThreads();
            int in = getInUserCountAsInt();
            int out = getOutUserCountAsInt();
            int initial = Math.min(getInUserCountBurstAsInt(), numThreads);
            inCount = in == 0 ? numThreads : in;
            outCount = out == 0 ? numThreads : out;
            burst = initial <= 0 ? inCount : initial;

            int iterations = numThreads < burst ? 1 : (int) Math.ceil((double) (numThreads - burst) / inCount);
            int lastCount = (numThreads - burst) % inCount;
            if (lastCount == 0) {
                lastCount = inCount;
            }
            descentOffset = delay + iterations * iteration + rampUp / inCount * lastCount
                    + 1000L * getFlightTimeAsInt();
        }
    }

    public String getThreadGroupDelay() {
        return getPropertyAsString(THREAD_GROUP_DELAY);
    }

    public void setThreadGroupDelay(String delay) {
        setProperty(THREAD_GROUP_DELAY, delay);
    }

    public String getInUserPeriod() {
        return getPropertyAsString(INC_USER_PERIOD);
    }

    public void setInUserPeriod(String value) {
        setProperty(INC_USER_PERIOD, value);
    }

    public String getInUserCount() {
        return getPropertyAsString(INC_USER_COUNT);
    }

    public void setInUserCount(String delay) {
        setProperty(INC_USER_COUNT, delay);
    }

    public String getInUserCountBurst() {
        return getPropertyAsString(INC_USER_COUNT_BURST);
    }

    public void setInUserCountBurst(String text) {
        setProperty(INC_USER_COUNT_BURST, text);
    }

    public String getFlightTime() {
        return getPropertyAsString(FLIGHT_TIME);
    }

    public void setFlightTime(String delay) {
        setProperty(FLIGHT_TIME, delay);
    }

    public String getOutUserPeriod() {
        return getPropertyAsString(DEC_USER_PERIOD);
    }

    public void setOutUserPeriod(String delay) {
        setProperty(DEC_USER_PERIOD, delay);
    }

    public String getOutUserCount() {
        return getPropertyAsString(DEC_USER_COUNT);
    }

    public void setOutUserCount(String delay) {
        setProperty(DEC_USER_COUNT, delay);
    }

    public String getRampUp() {
        return getPropertyAsString(RAMPUP);
    }

    public void setRampUp(String delay) {
        setProperty(RAMPUP, delay);
    }

    public int getThreadGroupDelayAsInt() {
        return getPropertyAsInt(THREAD_GROUP_DELAY);
    }

    public int getInUserPeriodAsInt() {
        return getPropertyAsInt(INC_USER_PERIOD);
    }

    public int getInUserCountAsInt() {
        return getPropertyAsInt(INC_USER_COUNT);
    }

    public int getInUserCountBurstAsInt() {
        return getPropertyAsInt(INC_USER_COUNT_BURST);
    }

    public int getRampUpAsInt() {
        return getPropertyAsInt(RAMPUP);
    }

    public int getFlightTimeAsInt() {
        return getPropertyAsInt(FLIGHT_TIME);
    }

    public int getOutUserPeriodAsInt() {
        return getPropertyAsInt(DEC_USER_PERIOD);
    }

    public int getOutUserCountAsInt() {
        return getPropertyAsInt(DEC_USER_COUNT);
    }

    public void setNumThreads(String execute) {
        setProperty(NUM_THREADS, execute);
    }

    public String getNumThreadsAsString() {
        return getPropertyAsString(NUM_THREADS);
    }
}
