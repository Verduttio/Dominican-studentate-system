import React from 'react';

interface FormattedTaskListProps {
    tasks: string[];
    groupByDay?: boolean;
}

const FormattedTaskList: React.FC<FormattedTaskListProps> = ({
    tasks,
    groupByDay = false
}) => {
    if (groupByDay) {
        return (
            <>
                {tasks.map((task, index) => {
                    const separatorIndex = task.indexOf(':');

                    const day = task.substring(0, separatorIndex);
                    const taskNames = task
                        .substring(separatorIndex + 1)
                        .split(',')
                        .map(name => name.trim());

                    return (
                        <React.Fragment key={`${task}-${index}`}>
                            {index > 0 && <br />}
                            {day}:{' '}
                            {taskNames.map((taskName, taskIndex) => (
                                <React.Fragment key={`${taskName}-${taskIndex}`}>
                                    {taskIndex > 0 && ', '}
                                    <strong>{taskName}</strong>
                                </React.Fragment>
                            ))}
                        </React.Fragment>
                    );
                })}
            </>
        );
    }

    return (
        <>
            {tasks.map((task, index) => {
                const [taskName, daysWithParen] = task.split(' (');
                const days = daysWithParen ? daysWithParen.replace(')', '') : null;

                return (
                    <React.Fragment key={`${task}-${index}`}>
                        {index !== 0 && ', '}
                        <strong>{taskName}</strong>
                        {days && ` (${days})`}
                    </React.Fragment>
                );
            })}
        </>
    );
};

export default FormattedTaskList;